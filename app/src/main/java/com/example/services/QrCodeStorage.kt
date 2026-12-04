package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Stores and retrieves the Admin's exact uploaded original UPI QR Code image
 * without altering pixels or generating fake QR codes.
 */
object QrCodeStorage {
    private const val QR_FILENAME = "mahi_original_upi_qr.png"
    private const val LOGO_FILENAME = "mahi_business_logo.png"

    data class QrSaveResult(
        val localFile: File,
        val base64: String,
        val mimeType: String
    )

    fun savePickedQrImage(context: Context, uri: Uri): Result<QrSaveResult> =
        savePickedImage(context, uri, QR_FILENAME, maxDim = 900, maxCloudBytes = 600_000, errorLabel = "QR image")

    fun savePickedLogoImage(context: Context, uri: Uri): Result<QrSaveResult> =
        savePickedImage(context, uri, LOGO_FILENAME, maxDim = 512, maxCloudBytes = 280_000, errorLabel = "Business Logo")

    private fun savePickedImage(
        context: Context,
        uri: Uri,
        fileName: String,
        maxDim: Int,
        maxCloudBytes: Int,
        errorLabel: String
    ): Result<QrSaveResult> {
        return try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/png"
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalStateException("Unable to read selected $errorLabel"))

            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return Result.failure(IllegalArgumentException("Selected file is not a valid image"))

            val outFile = File(context.filesDir, fileName)
            outFile.writeBytes(rawBytes)

            val bytesForCloud = if (rawBytes.size <= maxCloudBytes) {
                rawBytes
            } else {
                val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
                val scaled = if (ratio < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * ratio).toInt().coerceAtLeast(1),
                        (decoded.height * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else decoded
                ByteArrayOutputStream().use { bos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, bos)
                    bos.toByteArray()
                }
            }

            val base64 = Base64.encodeToString(bytesForCloud, Base64.NO_WRAP)
            Result.success(QrSaveResult(outFile, base64, mimeType))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getQrBitmap(context: Context, cloudBase64: String?): Bitmap? =
        getBitmapForFile(context, QR_FILENAME, cloudBase64)

    fun getLogoBitmap(context: Context, cloudBase64: String?): Bitmap? =
        getBitmapForFile(context, LOGO_FILENAME, cloudBase64)

    private fun getBitmapForFile(context: Context, fileName: String, cloudBase64: String?): Bitmap? {
        val localFile = File(context.filesDir, fileName)
        if (localFile.exists() && localFile.length() > 0L) {
            BitmapFactory.decodeFile(localFile.absolutePath)?.let { return it }
        }
        if (!cloudBase64.isNullOrBlank()) {
            return try {
                val bytes = Base64.decode(cloudBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    localFile.writeBytes(bytes)
                }
                bmp
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    fun getShareableQrUri(context: Context, cloudBase64: String?): Uri? {
        val localFile = getQrFile(context, cloudBase64) ?: return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            localFile
        )
    }

    fun getQrFile(context: Context, cloudBase64: String?): File? =
        getFileForAsset(context, QR_FILENAME, cloudBase64)

    fun getLogoFile(context: Context, cloudBase64: String?): File? =
        getFileForAsset(context, LOGO_FILENAME, cloudBase64)

    private fun getFileForAsset(context: Context, fileName: String, cloudBase64: String?): File? {
        val localFile = File(context.filesDir, fileName)
        if (!localFile.exists() && !cloudBase64.isNullOrBlank()) {
            try {
                localFile.writeBytes(Base64.decode(cloudBase64, Base64.DEFAULT))
            } catch (_: Exception) {
                return null
            }
        }
        return if (localFile.exists() && localFile.length() > 0L) localFile else null
    }
}
