package com.example.data.firebase

import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Locale

data class StorageUploadResult(
    val storagePath: String,
    val downloadUrl: String
)

class FirebaseStorageService(
    private val storageProvider: () -> FirebaseStorage = { Firebase.storage }
) {
    companion object {
        fun extForMime(mimeType: String): String {
            val lower = mimeType.lowercase(Locale.US)
            return when {
                lower.contains("jpeg") || lower.contains("jpg") -> "jpg"
                lower.contains("webp") -> "webp"
                else -> "png"
            }
        }

        fun safeImageMime(mimeType: String): String {
            val trimmed = mimeType.trim().lowercase(Locale.US)
            return if (trimmed.startsWith("image/")) trimmed else "image/png"
        }

        fun safeSegment(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "file" }

        fun upiQrStoragePath(businessId: String, mimeType: String): String =
            "businesses/${safeSegment(businessId)}/branding/original_upi_qr.${extForMime(mimeType)}"

        fun businessLogoStoragePath(businessId: String, mimeType: String): String =
            "businesses/${safeSegment(businessId)}/branding/business_logo.${extForMime(mimeType)}"

        fun billPdfStoragePath(businessId: String, customerId: String, billNumber: String): String =
            "businesses/${safeSegment(businessId)}/bills/${safeSegment(customerId)}/${safeSegment(billNumber)}.pdf"
    }

    suspend fun uploadOriginalUpiQr(
        businessId: String,
        ownerUid: String,
        file: File,
        mimeType: String
    ): Result<StorageUploadResult> {
        val path = upiQrStoragePath(businessId, mimeType)
        return uploadFile(
            path = path,
            file = file,
            contentType = safeImageMime(mimeType),
            customMetadata = mapOf("ownerUid" to ownerUid, "assetType" to "upi_qr")
        )
    }

    suspend fun uploadBusinessLogo(
        businessId: String,
        ownerUid: String,
        file: File,
        mimeType: String
    ): Result<StorageUploadResult> {
        val path = businessLogoStoragePath(businessId, mimeType)
        return uploadFile(
            path = path,
            file = file,
            contentType = safeImageMime(mimeType),
            customMetadata = mapOf("ownerUid" to ownerUid, "assetType" to "business_logo")
        )
    }

    suspend fun uploadBillPdf(
        businessId: String,
        ownerUid: String,
        customerId: String,
        customerUid: String,
        billNumber: String,
        pdfFile: File
    ): Result<StorageUploadResult> {
        val path = billPdfStoragePath(businessId, customerId, billNumber)
        return uploadFile(
            path = path,
            file = pdfFile,
            contentType = "application/pdf",
            customMetadata = mapOf(
                "ownerUid" to ownerUid,
                "customerId" to customerId,
                "customerUid" to customerUid,
                "billNumber" to billNumber
            )
        )
    }

    private suspend fun uploadFile(
        path: String,
        file: File,
        contentType: String,
        customMetadata: Map<String, String>
    ): Result<StorageUploadResult> {
        return try {
            val storage = storageProvider()
            val ref = storage.reference.child(path)
            val metaBuilder = StorageMetadata.Builder().setContentType(contentType)
            customMetadata.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    metaBuilder.setCustomMetadata(k, v)
                }
            }
            ref.putFile(Uri.fromFile(file), metaBuilder.build()).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(StorageUploadResult(storagePath = path, downloadUrl = url))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
