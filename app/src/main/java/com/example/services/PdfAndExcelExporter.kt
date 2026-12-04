package com.example.services

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.data.model.Bill
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Delivery
import com.example.data.model.Payment
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfAndExcelExporter {

    private fun exportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { mkdirs() }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun openHtmlFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/html")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Open Mahi Water Filter Website"))
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    fun generateCustomerStatementPdf(
        context: Context,
        business: Business,
        customer: Customer,
        monthLabel: String,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        openingBalance: Double,
        closingBalance: Double
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B5ED7")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10.5f
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        var y = 44f
        QrCodeStorage.getLogoBitmap(context, business.businessLogoBase64)?.let { logoBmp ->
            canvas.drawBitmap(logoBmp, null, Rect(pageWidth - 96, 28, pageWidth - 36, 88), null)
        }
        canvas.drawText(business.businessName, 36f, y, titlePaint)
        y += 18f
        canvas.drawText("${business.address} | Support: ${business.supportPhone}", 36f, y, textPaint)
        y += 16f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        y += 20f

        canvas.drawText("MONTHLY CUSTOMER CARD - $monthLabel", 36f, y, boldPaint)
        y += 18f
        canvas.drawText("Customer: ${customer.name} (${customer.customerCode}) | Mobile: ${customer.mobile}", 36f, y, textPaint)
        y += 15f
        canvas.drawText("Address: ${customer.address}, ${customer.area}", 36f, y, textPaint)
        y += 15f
        canvas.drawText("Rate/Jar: ₹${WhatsAppEngine.formatCurrency(customer.pricePerJar)} | Pending Empty Jars: ${customer.pendingEmptyJars}", 36f, y, textPaint)
        y += 22f

        // Table Header
        canvas.drawText("Date", 36f, y, boldPaint)
        canvas.drawText("Full", 130f, y, boldPaint)
        canvas.drawText("Empty", 180f, y, boldPaint)
        canvas.drawText("Amount", 240f, y, boldPaint)
        canvas.drawText("Paid", 320f, y, boldPaint)
        canvas.drawText("Balance", 400f, y, boldPaint)
        y += 8f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        y += 16f

        val allDates = (deliveries.map { it.dateKey } + payments.map { it.dateKey }).distinct().sorted()
        var running = openingBalance
        for (dateKey in allDates) {
            if (y > pageHeight - 170) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
            val dayDeliveries = deliveries.filter { it.dateKey == dateKey }
            val dayPayments = payments.filter { it.dateKey == dateKey && it.status == "CONFIRMED" }
            val fullSum = dayDeliveries.sumOf { it.fullJarsDelivered }
            val emptySum = dayDeliveries.sumOf { it.emptyJarsReturned }
            val amtSum = dayDeliveries.sumOf { it.totalAmount }
            val paySum = dayPayments.sumOf { it.amount }
            running += amtSum - paySum

            canvas.drawText(dateKey, 36f, y, textPaint)
            canvas.drawText(fullSum.toString(), 130f, y, textPaint)
            canvas.drawText(emptySum.toString(), 180f, y, textPaint)
            canvas.drawText("₹${WhatsAppEngine.formatCurrency(amtSum)}", 240f, y, textPaint)
            canvas.drawText("₹${WhatsAppEngine.formatCurrency(paySum)}", 320f, y, textPaint)
            canvas.drawText("₹${WhatsAppEngine.formatCurrency(running)}", 400f, y, textPaint)
            y += 16f
        }

        y += 10f
        canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        y += 20f
        val totalDeliveryAmt = deliveries.sumOf { it.totalAmount }
        val totalPaymentsAmt = payments.filter { it.status == "CONFIRMED" }.sumOf { it.amount }
        canvas.drawText(
            "Opening: ₹${WhatsAppEngine.formatCurrency(openingBalance)}  +  Deliveries: ₹${WhatsAppEngine.formatCurrency(totalDeliveryAmt)}  -  Payments: ₹${WhatsAppEngine.formatCurrency(totalPaymentsAmt)}  =  Closing: ₹${WhatsAppEngine.formatCurrency(closingBalance)}",
            36f,
            y,
            boldPaint
        )
        y += 24f

        drawBusinessQrFooter(context, canvas, business, 36f, y)
        doc.finishPage(page)

        val file = File(exportsDir(context), "Statement_${customer.customerCode}_$monthLabel.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateBillPdf(
        context: Context,
        business: Business,
        customer: Customer,
        bill: Bill
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B5ED7")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        var y = 50f
        QrCodeStorage.getLogoBitmap(context, business.businessLogoBase64)?.let { logoBmp ->
            canvas.drawBitmap(logoBmp, null, Rect(495, 32, 555, 92), null)
        }
        canvas.drawText(business.businessName, 40f, y, titlePaint)
        y += 18f
        canvas.drawText(business.tagline, 40f, y, textPaint)
        y += 16f
        canvas.drawText("${business.address} • Phone: ${business.supportPhone}", 40f, y, textPaint)
        y += 16f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 26f

        canvas.drawText("INVOICE / WATER BILL (#${bill.billNumber})", 40f, y, boldPaint)
        y += 20f
        canvas.drawText("Customer: ${customer.name} (${customer.customerCode})", 40f, y, textPaint)
        y += 16f
        canvas.drawText("Mobile: ${customer.mobile} | Area: ${customer.area}", 40f, y, textPaint)
        y += 16f
        canvas.drawText("Billing Cycle: ${bill.billingCycle} (${bill.startDate} to ${bill.endDate})", 40f, y, textPaint)
        y += 26f

        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 20f
        canvas.drawText("Total Water Jars Delivered:", 40f, y, textPaint)
        canvas.drawText("${bill.totalJars} Jars", 380f, y, boldPaint)
        y += 20f
        canvas.drawText("Current Period Charges:", 40f, y, textPaint)
        canvas.drawText("₹${WhatsAppEngine.formatCurrency(bill.totalAmount)}", 380f, y, boldPaint)
        y += 20f
        canvas.drawText("Previous Balance:", 40f, y, textPaint)
        canvas.drawText("₹${WhatsAppEngine.formatCurrency(bill.previousBalance)}", 380f, y, boldPaint)
        y += 20f
        canvas.drawText("Payments Received:", 40f, y, textPaint)
        canvas.drawText("- ₹${WhatsAppEngine.formatCurrency(bill.paymentsReceived)}", 380f, y, boldPaint)
        y += 14f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 22f
        canvas.drawText("Total Payable / Closing Balance:", 40f, y, boldPaint)
        canvas.drawText("₹${WhatsAppEngine.formatCurrency(bill.closingBalance)}", 380f, y, titlePaint)
        y += 34f

        drawBusinessQrFooter(context, canvas, business, 40f, y)
        doc.finishPage(page)

        val file = File(exportsDir(context), "Bill_${bill.billNumber}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generatePaymentReceiptPdf(
        context: Context,
        business: Business,
        customer: Customer,
        payment: Payment
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 520, 1).create())
        val canvas = page.canvas
        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B5ED7")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }

        var y = 48f
        canvas.drawText("${business.businessName} - PAYMENT RECEIPT", 36f, y, titlePaint)
        y += 24f
        canvas.drawText("Date: ${payment.dateKey}", 36f, y, textPaint); y += 18f
        canvas.drawText("Customer: ${customer.name} (${customer.customerCode})", 36f, y, textPaint); y += 18f
        canvas.drawText("Amount Received: ₹${WhatsAppEngine.formatCurrency(payment.amount)}", 36f, y, boldPaint); y += 18f
        canvas.drawText("Payment Method: ${payment.method} (${payment.paymentType})", 36f, y, textPaint); y += 18f
        canvas.drawText("Reference/UTR: ${payment.referenceId.ifBlank { "N/A" }}", 36f, y, textPaint); y += 18f
        canvas.drawText("Verification Status: ${payment.status}", 36f, y, textPaint); y += 18f
        canvas.drawText("Updated Customer Balance: ₹${WhatsAppEngine.formatCurrency(customer.currentBalance)}", 36f, y, boldPaint); y += 26f
        canvas.drawText(business.invoiceFooter, 36f, y, textPaint)
        doc.finishPage(page)

        val file = File(exportsDir(context), "Receipt_${payment.dateKey}_${customer.customerCode}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateTabularReportPdf(
        context: Context,
        business: Business,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        summaryLine: String
    ): File {
        val doc = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B5ED7")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val textPaint = Paint().apply { color = Color.DKGRAY; textSize = 9.5f }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

        var y = 40f
        canvas.drawText("${business.businessName} — $reportTitle", 32f, y, titlePaint)
        y += 20f
        val colWidth = (pageWidth - 64f) / headers.size.coerceAtLeast(1)
        headers.forEachIndexed { idx, h ->
            canvas.drawText(h.take(22), 32f + idx * colWidth, y, boldPaint)
        }
        y += 8f
        canvas.drawLine(32f, y, pageWidth - 32f, y, linePaint)
        y += 16f

        for (row in rows) {
            if (y > pageHeight - 60) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 40f
            }
            row.forEachIndexed { idx, cell ->
                canvas.drawText(cell.take(24), 32f + idx * colWidth, y, textPaint)
            }
            y += 15f
        }
        y += 10f
        canvas.drawLine(32f, y, pageWidth - 32f, y, linePaint)
        y += 18f
        canvas.drawText(summaryLine, 32f, y, boldPaint)
        doc.finishPage(page)

        val safeName = reportTitle.replace(Regex("[^a-zA-Z0-9_]+"), "_")
        val file = File(exportsDir(context), "${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates an Excel-compatible SpreadsheetML (.xls) file that opens cleanly in Excel & Google Sheets.
     */
    fun generateExcelReport(
        context: Context,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
        fun esc(v: String) = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\"?>\n")
        sb.append("<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">\n")
        sb.append("<Worksheet ss:Name=\"Report\"><Table>\n")
        sb.append("<Row>")
        headers.forEach { sb.append("<Cell><Data ss:Type=\"String\">${esc(it)}</Data></Cell>") }
        sb.append("</Row>\n")
        rows.forEach { row ->
            sb.append("<Row>")
            row.forEach { cell ->
                val num = cell.replace("₹", "").replace(",", "").trim().toDoubleOrNull()
                if (num != null) {
                    sb.append("<Cell><Data ss:Type=\"Number\">$num</Data></Cell>")
                } else {
                    sb.append("<Cell><Data ss:Type=\"String\">${esc(cell)}</Data></Cell>")
                }
            }
            sb.append("</Row>\n")
        }
        sb.append("</Table></Worksheet></Workbook>")

        val safeName = reportTitle.replace(Regex("[^a-zA-Z0-9_]+"), "_")
        val file = File(exportsDir(context), "${safeName}.xls")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun generateCsvReport(
        context: Context,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
        fun csvEsc(v: String): String {
            val cleaned = v.replace("\"", "\"\"")
            return "\"$cleaned\""
        }
        val sb = StringBuilder()
        sb.append(headers.joinToString(",") { csvEsc(it) }).append("\n")
        rows.forEach { row ->
            sb.append(row.joinToString(",") { csvEsc(it) }).append("\n")
        }
        val safeName = reportTitle.replace(Regex("[^a-zA-Z0-9_]+"), "_")
        val file = File(exportsDir(context), "${safeName}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun safeResString(context: Context, resId: Int): String =
        runCatching { context.getString(resId).trim() }.getOrDefault("")

    private fun jsEscape(value: String): String =
        value.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", " ")

    /**
     * Generates a complete standalone responsive HTML5 Website for MAHI WATER FILTER
     * including Home, About Us, Services, Water Delivery, Contact Us, WhatsApp button,
     * Original Business UPI QR Code, APK download card, and Firebase Phone OTP Login
     * with reCAPTCHA verification for Admin (+919860982535), Staff, and Customers.
     */
    fun generateResponsiveWebsiteHtml(context: Context, business: Business): File {
        val qrSrc = when {
            business.upiQrStorageUrl.isNotBlank() -> business.upiQrStorageUrl.trim()
            business.upiQrBase64.isNotBlank() -> "data:${business.upiQrMimeType};base64,${business.upiQrBase64}"
            else -> ""
        }
        val qrImgTag = if (qrSrc.isNotBlank()) {
            "<img src=\"$qrSrc\" alt=\"Mahi Water Filter UPI QR Code\" style=\"max-width:260px;border-radius:16px;border:4px solid #0B5ED7;background:#fff;padding:8px;\"/>"
        } else {
            "<p style=\"color:#64748b;\">UPI QR Code will appear here once uploaded by Admin.</p>"
        }
        val logoSrc = when {
            business.businessLogoUrl.isNotBlank() -> business.businessLogoUrl.trim()
            business.businessLogoBase64.isNotBlank() -> "data:${business.businessLogoMimeType};base64,${business.businessLogoBase64}"
            else -> ""
        }
        val logoHtml = if (logoSrc.isNotBlank()) {
            "<img src=\"$logoSrc\" alt=\"${business.businessName} Logo\" style=\"width:72px;height:72px;object-fit:contain;border-radius:16px;background:#fff;padding:6px;margin-bottom:10px;\"/><br/>"
        } else ""
        val waDigits = WhatsAppEngine.normalizeIndianPhone(business.whatsappNumber.ifBlank { business.supportPhone })
        val apkVer = business.latestApkVersion.ifBlank { BuildConfig.VERSION_NAME }
        val apkCode = business.latestApkCode.coerceAtLeast(BuildConfig.VERSION_CODE.toLong())
        val apkDate = business.latestApkReleaseDate.ifBlank { "Latest Build" }
        val apkNotes = business.latestApkNotes.ifBlank { "Includes Admin, Delivery Boy, Customer portals, Voice AI, & UPI QR." }
        val apkUrl = business.latestApkUrl.trim()
        val apkActionHtml = if (apkUrl.startsWith("https://", ignoreCase = true) || apkUrl.startsWith("http://", ignoreCase = true)) {
            "<a class=\"btn\" href=\"$apkUrl\" download>Download Android App (APK) v$apkVer</a>"
        } else {
            "<a class=\"btn\" href=\"https://wa.me/$waDigits?text=Please%20send%20the%20latest%20Mahi%20Water%20Filter%20Android%20APK%20(v$apkVer)\">Request Latest APK on WhatsApp (v$apkVer)</a>"
        }

        val fbApiKey = safeResString(context, R.string.google_api_key)
        val fbProjectId = safeResString(context, R.string.project_id)
        val fbAuthDomain = if (fbProjectId.isNotBlank()) "$fbProjectId.firebaseapp.com" else ""
        val fbStorageBucket = safeResString(context, R.string.google_storage_bucket)
        val fbSenderId = safeResString(context, R.string.gcm_defaultSenderId)
        val fbAppId = safeResString(context, R.string.google_app_id)
        val fbDatabaseId = safeResString(context, R.string.firestore_database_id)

        val html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>${business.businessName}</title>
              <style>
                body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:#f4f8fe;color:#0f172a;}
                header{background:linear-gradient(135deg,#0B5ED7,#0891B2);color:#fff;padding:36px 20px;text-align:center;}
                nav{display:flex;justify-content:center;gap:16px;flex-wrap:wrap;background:#fff;padding:12px;box-shadow:0 2px 8px rgba(0,0,0,0.06);position:sticky;top:0;z-index:10;}
                nav a{color:#0B5ED7;text-decoration:none;font-weight:600;padding:6px 12px;}
                .container{max-width:1040px;margin:24px auto;padding:0 16px;}
                .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(260px,1fr));gap:18px;}
                .card{background:#fff;border-radius:18px;padding:22px;box-shadow:0 4px 16px rgba(11,94,215,0.08);}
                .btn{display:inline-block;background:#0B5ED7;color:#fff;padding:12px 20px;border-radius:12px;text-decoration:none;font-weight:600;margin-top:8px;border:none;cursor:pointer;font-size:15px;}
                .btn:disabled{background:#94a3b8;cursor:not-allowed;}
                .btn-wa{background:#16A34A;}
                .btn-outline{background:#fff;color:#0B5ED7;border:1.5px solid #0B5ED7;}
                .btn-danger{background:#dc2626;}
                .tabs{display:flex;gap:8px;flex-wrap:wrap;margin:12px 0;}
                .tab-btn{padding:8px 14px;border-radius:10px;border:1px solid #cbd5e1;background:#f8fafc;color:#334155;font-weight:600;cursor:pointer;}
                .tab-btn.active{background:#0B5ED7;color:#fff;border-color:#0B5ED7;}
                .field{margin:10px 0;}
                .field label{display:block;font-size:13px;font-weight:600;color:#334155;margin-bottom:4px;}
                .field input{width:100%;box-sizing:border-box;padding:11px 12px;border:1px solid #cbd5e1;border-radius:10px;font-size:15px;}
                .alert{padding:10px 14px;border-radius:10px;margin:10px 0;font-size:14px;display:none;}
                .alert.error{background:#fef2f2;color:#b91c1c;border:1px solid #fecaca;display:block;}
                .alert.success{background:#f0fdf4;color:#15803d;border:1px solid #bbf7d0;display:block;}
                .alert.info{background:#eff6ff;color:#1d4ed8;border:1px solid #bfdbfe;display:block;}
                .muted{font-size:13px;color:#475569;}
                footer{background:#0f172a;color:#cbd5e1;text-align:center;padding:24px;margin-top:40px;}
              </style>
            </head>
            <body>
              <header>
                $logoHtml
                <h1>${business.businessName}</h1>
                <p>${business.tagline}</p>
                <a class="btn btn-wa" href="https://wa.me/$waDigits?text=Namaste%20Mahi%20Water%20Filter!%20I%20would%20like%20to%20order%20water%20jars.">Order on WhatsApp</a>
              </header>
              <nav>
                <a href="#home">Home</a>
                <a href="#portal-login">OTP Login</a>
                <a href="#apk-download">Download APK</a>
                <a href="#about">About Us</a>
                <a href="#services">Our Services</a>
                <a href="#delivery">Water Delivery</a>
                <a href="#payment">Online Payment QR</a>
                <a href="#contact">Contact Us</a>
              </nav>
              <div class="container">
                <section id="home" class="card">
                  <h2>Pure, Hygienic 20L RO Water Jars</h2>
                  <p>Serving homes, offices, shops, and events with daily doorstep delivery. Timings: <b>${business.deliveryTimings}</b> (${business.workingDays}).</p>
                  <p>Standard Jar Rate: <b>₹${WhatsAppEngine.formatCurrency(business.defaultJarPrice)}</b> per 20L jar.</p>
                </section>

                <section id="portal-login" class="card" style="margin-top:18px;border-top:4px solid #0B5ED7;">
                  <h2>Mobile OTP Login (Admin / Delivery Staff / Customer)</h2>
                  <p class="muted">Real SMS OTP via Firebase Phone Authentication + Google reCAPTCHA verification. Main Admin mobile: <b>+919860982535</b></p>

                  <div id="auth-status-banner" class="alert"></div>

                  <div id="login-form-box">
                    <div class="tabs" role="tablist">
                      <button type="button" class="tab-btn active" data-portal="OWNER">Admin (+919860982535)</button>
                      <button type="button" class="tab-btn" data-portal="DELIVERY_BOY">Delivery Staff</button>
                      <button type="button" class="tab-btn" data-portal="CUSTOMER">Customer</button>
                    </div>

                    <div class="field">
                      <label for="otp-mobile">Indian Mobile Number (+91, 10 digits)</label>
                      <input id="otp-mobile" type="tel" maxlength="14" placeholder="Enter 10-digit mobile (e.g. 9860982535)" value="9860982535" autocomplete="tel" />
                    </div>

                    <div id="recaptcha-container" style="margin:12px 0;"></div>

                    <div style="display:flex;gap:10px;flex-wrap:wrap;align-items:center;">
                      <button id="send-otp-btn" type="button" class="btn">Send OTP</button>
                      <button id="resend-otp-btn" type="button" class="btn btn-outline" style="display:none;" disabled>Resend OTP (30s)</button>
                    </div>

                    <div id="otp-verify-box" style="display:none;margin-top:14px;padding-top:14px;border-top:1px solid #e2e8f0;">
                      <div class="field">
                        <label for="otp-code">6-Digit SMS OTP</label>
                        <input id="otp-code" type="number" inputmode="numeric" placeholder="Enter 6-digit OTP" />
                      </div>
                      <p id="otp-expiry-text" class="muted">OTP valid for 05:00</p>
                      <button id="verify-otp-btn" type="button" class="btn btn-wa">Verify OTP & Sign In</button>
                    </div>
                  </div>

                  <div id="signed-in-panel" style="display:none;margin-top:12px;">
                    <h3 id="portal-welcome-title" style="margin:0 0 6px 0;">Signed In</h3>
                    <p id="portal-role-details" class="muted"></p>
                    <div id="portal-summary-box" style="margin:10px 0;"></div>
                    <button id="logout-btn" type="button" class="btn btn-danger">Logout</button>
                  </div>
                </section>

                <section id="apk-download" class="card" style="margin-top:18px;border-left:5px solid #0B5ED7;">
                  <h3>Download Android App (APK) • v$apkVer (Build $apkCode)</h3>
                  <p><b>Release Date:</b> $apkDate</p>
                  <p>$apkNotes</p>
                  $apkActionHtml
                  <p style="font-size:13px;color:#475569;margin-top:10px;"><b>Install & Update Guide:</b> Tap the downloaded <code>.apk</code> in Android Downloads, allow installation from browser/Files if prompted, and tap Install/Update directly without uninstalling so all customer, delivery, and payment records stay intact.</p>
                </section>
                <div class="grid" style="margin-top:18px;">
                  <section id="about" class="card">
                    <h3>About Us</h3>
                    <p>${business.businessName} provides multi-stage RO + UV purified drinking water jars sanitized before every refill.</p>
                  </section>
                  <section id="services" class="card">
                    <h3>Our Services</h3>
                    <ul>
                      <li>Daily & Alternate Day Home Jar Delivery</li>
                      <li>Corporate Office & Shop Bulk Supply</li>
                      <li>Wedding & Event Chilled Water Jars</li>
                    </ul>
                  </section>
                  <section id="delivery" class="card">
                    <h3>Water Delivery & Customer Portal</h3>
                    <p>Track your daily jar deliveries, empty jar returns, monthly card, and invoices directly in the Mahi Water Filter mobile app or Mobile OTP Portal above.</p>
                  </section>
                </div>
                <div class="grid" style="margin-top:18px;">
                  <section id="payment" class="card" style="text-align:center;">
                    <h3>Online Payment UPI QR Code</h3>
                    $qrImgTag
                    <p><b>UPI ID:</b> ${business.upiId}</p>
                  </section>
                  <section id="contact" class="card">
                    <h3>Contact Us</h3>
                    <p><b>Address:</b> ${business.address}</p>
                    <p><b>Support Phone:</b> ${business.supportPhone}</p>
                    <p><b>WhatsApp:</b> ${business.whatsappNumber.ifBlank { business.supportPhone }}</p>
                    <a class="btn btn-wa" href="https://wa.me/$waDigits">Chat on WhatsApp</a>
                    <a class="btn" href="tel:${business.supportPhone}">Call Support</a>
                  </section>
                </div>
              </div>
              <footer>
                <p>© ${business.businessName} — ${business.invoiceFooter}</p>
              </footer>

              <script type="module">
                import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
                import { getAuth, RecaptchaVerifier, signInWithPhoneNumber, onAuthStateChanged, signOut } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
                import { getFirestore, doc, getDoc, setDoc, updateDoc, collection, query, where, getDocs, serverTimestamp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";

                const ADMIN_E164 = "+919860982535";
                const ADMIN_LOCAL = "9860982535";
                const BIZ_ID = "mahi_water_filter";
                const OTP_EXPIRY_MS = 5 * 60 * 1000;

                const firebaseConfig = {
                  apiKey: "${jsEscape(fbApiKey)}",
                  authDomain: "${jsEscape(fbAuthDomain)}",
                  projectId: "${jsEscape(fbProjectId)}",
                  storageBucket: "${jsEscape(fbStorageBucket)}",
                  messagingSenderId: "${jsEscape(fbSenderId)}",
                  appId: "${jsEscape(fbAppId)}"
                };
                const databaseId = "${jsEscape(fbDatabaseId)}";

                let selectedPortal = "OWNER";
                let confirmationResult = null;
                let otpSentAtMs = 0;
                let countdownTimer = null;

                const statusBanner = document.getElementById("auth-status-banner");
                const mobileInput = document.getElementById("otp-mobile");
                const otpInput = document.getElementById("otp-code");
                const sendOtpBtn = document.getElementById("send-otp-btn");
                const resendOtpBtn = document.getElementById("resend-otp-btn");
                const verifyOtpBtn = document.getElementById("verify-otp-btn");
                const otpVerifyBox = document.getElementById("otp-verify-box");
                const otpExpiryText = document.getElementById("otp-expiry-text");
                const loginFormBox = document.getElementById("login-form-box");
                const signedInPanel = document.getElementById("signed-in-panel");
                const portalWelcomeTitle = document.getElementById("portal-welcome-title");
                const portalRoleDetails = document.getElementById("portal-role-details");
                const portalSummaryBox = document.getElementById("portal-summary-box");
                const logoutBtn = document.getElementById("logout-btn");

                function escHtml(v) {
                  return String(v == null ? "" : v)
                    .replace(/&/g, "&amp;")
                    .replace(/</g, "&lt;")
                    .replace(/>/g, "&gt;")
                    .replace(/"/g, "&quot;");
                }

                function showBanner(type, text) {
                  statusBanner.className = "alert " + type;
                  statusBanner.textContent = text;
                }

                function normalizeIndianPhone(raw) {
                  let digits = (raw || "").replace(/\D/g, "");
                  if (digits.startsWith("91") && digits.length === 12) digits = digits.slice(2);
                  else if (digits.startsWith("0") && digits.length === 11) digits = digits.slice(1);
                  if (!/^[6-9]\d{9}$/.test(digits)) return null;
                  return { local: digits, e164: "+91" + digits };
                }

                function mapWebAuthError(err) {
                  const code = (err && err.code) || "";
                  const msg = (err && err.message) || "";
                  if (code === "auth/invalid-phone-number") return "Please enter a valid 10-digit Indian mobile number (+91).";
                  if (code === "auth/invalid-verification-code") return "Invalid 6-digit OTP. Please check the SMS and try again.";
                  if (code === "auth/code-expired") return "OTP expired after 5 minutes. Tap Resend OTP for a fresh code.";
                  if (code === "auth/too-many-requests") return "Too many OTP attempts. Please wait a few minutes and try again.";
                  if (code === "auth/operation-not-allowed") return "Phone OTP login is not enabled in Firebase Authentication.";
                  if (code === "auth/captcha-check-failed" || code === "auth/missing-recaptcha-token") return "reCAPTCHA verification failed. Complete the checkbox and try again.";
                  if (code === "auth/unauthorized-domain") return "Website domain is not in Firebase Authorized Domains. Open over HTTPS from your authorized domain.";
                  if (code === "auth/network-request-failed") return "Network error. Please check your internet connection.";
                  return msg || "OTP authentication error. Please try again.";
                }

                document.querySelectorAll(".tab-btn").forEach((btn) => {
                  btn.addEventListener("click", () => {
                    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
                    btn.classList.add("active");
                    selectedPortal = btn.getAttribute("data-portal") || "CUSTOMER";
                    if (selectedPortal === "OWNER" && !mobileInput.value.trim()) {
                      mobileInput.value = ADMIN_LOCAL;
                    }
                  });
                });

                if (location.protocol === "file:" || location.protocol === "content:") {
                  showBanner("info", "Host this HTML page on HTTPS (or Firebase Hosting) with the domain added to Firebase Authorized Domains so Google reCAPTCHA can send SMS OTPs.");
                }

                if (!firebaseConfig.apiKey || !firebaseConfig.projectId) {
                  showBanner("error", "Firebase web configuration is missing. Export from the connected Android app.");
                } else {
                  const app = initializeApp(firebaseConfig);
                  const auth = getAuth(app);
                  auth.languageCode = "en";
                  const db = databaseId ? getFirestore(app, databaseId) : getFirestore(app);

                  function ensureRecaptcha() {
                    if (window.recaptchaVerifier) {
                      return window.recaptchaVerifier;
                    }
                    window.recaptchaVerifier = new RecaptchaVerifier(auth, "recaptcha-container", {
                      size: "normal",
                      callback: () => {
                        showBanner("info", "reCAPTCHA verified. Ready to send SMS OTP.");
                      },
                      "expired-callback": () => {
                        showBanner("error", "reCAPTCHA expired. Please complete reCAPTCHA again.");
                      }
                    });
                    window.recaptchaVerifier.render();
                    return window.recaptchaVerifier;
                  }

                  function startTimers() {
                    otpSentAtMs = Date.now();
                    let resendLeft = 30;
                    resendOtpBtn.style.display = "inline-block";
                    resendOtpBtn.disabled = true;
                    resendOtpBtn.textContent = "Resend OTP (" + resendLeft + "s)";
                    if (countdownTimer) clearInterval(countdownTimer);
                    countdownTimer = setInterval(() => {
                      resendLeft = Math.max(0, resendLeft - 1);
                      if (resendLeft > 0) {
                        resendOtpBtn.disabled = true;
                        resendOtpBtn.textContent = "Resend OTP (" + resendLeft + "s)";
                      } else {
                        resendOtpBtn.disabled = false;
                        resendOtpBtn.textContent = "Resend OTP";
                      }
                      const remainingMs = Math.max(0, OTP_EXPIRY_MS - (Date.now() - otpSentAtMs));
                      const mins = Math.floor(remainingMs / 60000);
                      const secs = Math.floor((remainingMs % 60000) / 1000);
                      otpExpiryText.textContent = remainingMs > 0
                        ? "OTP expires in " + String(mins).padStart(2, "0") + ":" + String(secs).padStart(2, "0")
                        : "OTP expired (5 minutes limit). Please request a new OTP.";
                      if (remainingMs === 0 && resendLeft === 0) {
                        clearInterval(countdownTimer);
                      }
                    }, 1000);
                  }

                  async function sendOtpFlow() {
                    const parsed = normalizeIndianPhone(mobileInput.value);
                    if (!parsed) {
                      showBanner("error", "Enter a valid 10-digit Indian mobile number.");
                      return;
                    }
                    if (selectedPortal === "OWNER" && parsed.e164 !== ADMIN_E164) {
                      showBanner("error", "Only registered Admin mobile number 9860982535 can sign in to the Admin Portal.");
                      return;
                    }
                    try {
                      sendOtpBtn.disabled = true;
                      const verifier = ensureRecaptcha();
                      confirmationResult = await signInWithPhoneNumber(auth, parsed.e164, verifier);
                      otpVerifyBox.style.display = "block";
                      otpInput.value = "";
                      startTimers();
                      showBanner("success", "6-digit SMS OTP sent to " + parsed.e164 + ".");
                    } catch (err) {
                      if (window.recaptchaVerifier) {
                        try { window.recaptchaVerifier.clear(); } catch (_) {}
                        window.recaptchaVerifier = null;
                      }
                      showBanner("error", mapWebAuthError(err));
                    } finally {
                      sendOtpBtn.disabled = false;
                    }
                  }

                  sendOtpBtn.addEventListener("click", sendOtpFlow);
                  resendOtpBtn.addEventListener("click", sendOtpFlow);

                  verifyOtpBtn.addEventListener("click", async () => {
                    const code = (otpInput.value || "").replace(/\D/g, "");
                    if (code.length !== 6) {
                      showBanner("error", "Please enter the valid 6-digit OTP sent by SMS.");
                      return;
                    }
                    if (!confirmationResult) {
                      showBanner("error", "Please tap Send OTP first.");
                      return;
                    }
                    if (Date.now() - otpSentAtMs > OTP_EXPIRY_MS) {
                      showBanner("error", "OTP expired after 5 minutes. Tap Resend OTP for a new code.");
                      return;
                    }
                    try {
                      verifyOtpBtn.disabled = true;
                      await confirmationResult.confirm(code);
                      showBanner("success", "OTP verified! Loading your workspace...");
                    } catch (err) {
                      showBanner("error", mapWebAuthError(err));
                    } finally {
                      verifyOtpBtn.disabled = false;
                    }
                  });

                  logoutBtn.addEventListener("click", async () => {
                    await signOut(auth);
                    confirmationResult = null;
                    otpVerifyBox.style.display = "none";
                    showBanner("info", "Signed out successfully.");
                  });

                  async function handleAuthenticatedUser(user) {
                    if (!user) {
                      loginFormBox.style.display = "block";
                      signedInPanel.style.display = "none";
                      return;
                    }
                    const phone = user.phoneNumber || "";
                    const parsed = normalizeIndianPhone(phone);
                    const tenDigits = parsed ? parsed.local : "";
                    const e164 = parsed ? parsed.e164 : phone;

                    const userRef = doc(db, "users", user.uid);
                    const userSnap = await getDoc(userRef);

                    if (e164 === ADMIN_E164) {
                      if (!userSnap.exists()) {
                        await setDoc(userRef, {
                          userId: user.uid,
                          email: user.email || "",
                          displayName: "Mahi Admin (+919860982535)",
                          role: "OWNER",
                          businessId: BIZ_ID,
                          linkedCustomerId: "",
                          linkedStaffId: "",
                          preferredLanguage: "EN",
                          createdAt: serverTimestamp(),
                          updatedAt: serverTimestamp()
                        });
                      } else if (userSnap.data().role !== "OWNER") {
                        await updateDoc(userRef, {
                          role: "OWNER",
                          businessId: BIZ_ID,
                          updatedAt: serverTimestamp()
                        });
                      }
                      const bizSnap = await getDoc(doc(db, "businesses", BIZ_ID));
                      const bizData = bizSnap.exists() ? bizSnap.data() : {};
                      const custSnap = await getDocs(collection(db, "businesses", BIZ_ID, "customers"));
                      loginFormBox.style.display = "none";
                      signedInPanel.style.display = "block";
                      portalWelcomeTitle.textContent = "Admin Portal Verified (" + e164 + ")";
                      portalRoleDetails.textContent = "Role: OWNER (Full Admin Access) • All existing business data preserved.";
                      portalSummaryBox.innerHTML =
                        "<p><b>Business:</b> " + escHtml(bizData.businessName || "MAHI WATER FILTER") + "</p>" +
                        "<p><b>Registered Customers:</b> " + Number(custSnap.size) + "</p>" +
                        "<p><b>Default 20L Jar Rate:</b> ₹" + Number(bizData.defaultJarPrice || 20) + "</p>";
                      return;
                    }

                    if (selectedPortal === "OWNER") {
                      await signOut(auth);
                      showBanner("error", "Mobile " + e164 + " is not authorized for the Admin Portal.");
                      return;
                    }

                    const staffCol = collection(db, "businesses", BIZ_ID, "staff");
                    let staffSnap = await getDocs(query(staffCol, where("mobile", "==", tenDigits)));
                    if (staffSnap.empty && e164) {
                      staffSnap = await getDocs(query(staffCol, where("mobileE164", "==", e164)));
                    }
                    if (!staffSnap.empty && (selectedPortal === "DELIVERY_BOY" || userSnap.data()?.role === "DELIVERY_BOY")) {
                      const sDoc = staffSnap.docs[0];
                      const sData = sDoc.data();
                      if (sData.active === false) {
                        await signOut(auth);
                        showBanner("error", "Account disabled by Admin.");
                        return;
                      }
                      if (!sData.staffUid) {
                        await updateDoc(sDoc.ref, { staffUid: user.uid, updatedAt: serverTimestamp() });
                      }
                      const accessRef = doc(db, "businesses", BIZ_ID, "staff_access", user.uid);
                      const accessSnap = await getDoc(accessRef);
                      if (!accessSnap.exists()) {
                        await setDoc(accessRef, {
                          ownerUid: sData.ownerUid || user.uid,
                          staffUid: user.uid,
                          staffId: sDoc.id,
                          permissions: sData.permissions || {},
                          createdAt: serverTimestamp()
                        });
                      }
                      if (!userSnap.exists()) {
                        await setDoc(userRef, {
                          userId: user.uid,
                          email: "",
                          displayName: sData.name || ("Staff " + e164),
                          role: "DELIVERY_BOY",
                          businessId: BIZ_ID,
                          linkedCustomerId: "",
                          linkedStaffId: sDoc.id,
                          preferredLanguage: "EN",
                          createdAt: serverTimestamp(),
                          updatedAt: serverTimestamp()
                        });
                      }
                      loginFormBox.style.display = "none";
                      signedInPanel.style.display = "block";
                      portalWelcomeTitle.textContent = "Delivery Staff: " + (sData.name || e164);
                      portalRoleDetails.textContent = "Role: DELIVERY_BOY • Area: " + (sData.assignedArea || "All");
                      portalSummaryBox.innerHTML = "<p>Open the Android App for route delivery, voice AI, and empty jar entry.</p>";
                      return;
                    }

                    const custCol = collection(db, "businesses", BIZ_ID, "customers");
                    let custSnap = await getDocs(query(custCol, where("mobile", "==", tenDigits)));
                    if (custSnap.empty && e164) {
                      custSnap = await getDocs(query(custCol, where("mobileE164", "==", e164)));
                    }
                    if (!custSnap.empty) {
                      const cDoc = custSnap.docs[0];
                      const cData = cDoc.data();
                      if (cData.status !== "ACTIVE") {
                        await signOut(auth);
                        showBanner("error", "Customer account is INACTIVE. Contact Mahi Water Filter Admin.");
                        return;
                      }
                      if (!cData.customerUid) {
                        await updateDoc(cDoc.ref, { customerUid: user.uid, updatedAt: serverTimestamp() });
                      }
                      if (!userSnap.exists()) {
                        await setDoc(userRef, {
                          userId: user.uid,
                          email: "",
                          displayName: cData.name || ("Customer " + e164),
                          role: "CUSTOMER",
                          businessId: BIZ_ID,
                          linkedCustomerId: cDoc.id,
                          linkedStaffId: "",
                          preferredLanguage: "EN",
                          createdAt: serverTimestamp(),
                          updatedAt: serverTimestamp()
                        });
                      }
                      loginFormBox.style.display = "none";
                      signedInPanel.style.display = "block";
                      portalWelcomeTitle.textContent = "Welcome, " + (cData.name || e164);
                      portalRoleDetails.textContent = "Customer ID: " + (cData.customerCode || cDoc.id) + " • Area: " + (cData.area || "");
                      portalSummaryBox.innerHTML =
                        "<p><b>Pending Bill Balance:</b> ₹" + Number(cData.currentBalance || 0) + "</p>" +
                        "<p><b>Empty Jars Pending Return:</b> " + Number(cData.pendingEmptyJars || 0) + "</p>";
                      return;
                    }

                    await signOut(auth);
                    showBanner("error", "Mobile " + e164 + " is not registered in Mahi Water Filter. Contact Admin (+919860982535).");
                  }

                  onAuthStateChanged(auth, (user) => {
                    handleAuthenticatedUser(user).catch((err) => {
                      showBanner("error", mapWebAuthError(err));
                    });
                  });
                }
              </script>
            </body>
            </html>
        """.trimIndent()
        val file = File(exportsDir(context), "Mahi_Water_Filter_Website.html")
        file.writeText(html, Charsets.UTF_8)
        return file
    }

    private fun drawBusinessQrFooter(
        context: Context,
        canvas: Canvas,
        business: Business,
        x: Float,
        y: Float
    ) {
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply { color = Color.DKGRAY; textSize = 10f }

        canvas.drawText("Scan Original Business UPI QR Code to Pay:", x, y, boldPaint)
        canvas.drawText("UPI ID: ${business.upiId}", x, y + 16f, textPaint)
        canvas.drawText("Support: ${business.supportPhone}", x, y + 32f, textPaint)

        val qrBitmap: Bitmap? = QrCodeStorage.getQrBitmap(context, business.upiQrBase64)
        if (qrBitmap != null) {
            val destRect = Rect(x.toInt() + 340, y.toInt() - 10, x.toInt() + 470, y.toInt() + 120)
            canvas.drawBitmap(qrBitmap, null, destRect, null)
        }
    }
}
