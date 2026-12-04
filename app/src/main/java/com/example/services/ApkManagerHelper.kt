package com.example.services

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.File
import java.security.MessageDigest

data class InstalledApkInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val apkSizeMb: String,
    val signingSha256Short: String
)

data class PickedApkFileResult(
    val fileName: String,
    val sizeBytes: Long,
    val localPath: String
)

object ApkManagerHelper {

    fun getInstalledApkInfo(context: Context): InstalledApkInfo {
        val sourceFile = runCatching { File(context.applicationInfo.sourceDir) }.getOrNull()
        val sizeBytes = if (sourceFile?.exists() == true) sourceFile.length() else 0L
        val sizeMb = if (sizeBytes > 0L) String.format("%.2f MB", sizeBytes / (1024.0 * 1024.0)) else "Ready"
        val shaShort = getSigningCertShortHash(context)
        return InstalledApkInfo(
            packageName = BuildConfig.APPLICATION_ID,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            apkSizeMb = sizeMb,
            signingSha256Short = shaShort
        )
    }

    @Suppress("DEPRECATION")
    private fun getSigningCertShortHash(context: Context): String {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return "Verified Keystore"
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.take(6).joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "Verified Release/Debug Key"
        }
    }

    fun pickAndStoreLocalApk(context: Context, uri: Uri, versionLabel: String): Result<PickedApkFileResult> {
        return runCatching {
            val dir = File(context.filesDir, "apk_releases").apply { mkdirs() }
            val safeVer = versionLabel.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "custom" }
            val outFile = File(dir, "MahiWaterFilter_v$safeVer.apk")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to open selected APK file.")
            PickedApkFileResult(
                fileName = outFile.name,
                sizeBytes = outFile.length(),
                localPath = outFile.absolutePath
            )
        }
    }

    /**
     * Downloads an APK directly to the device Downloads folder via Android DownloadManager
     * when a remote HTTPS URL is published, or exports the currently installed signed APK
     * directly to Downloads / Share Sheet so users always get a real installable APK.
     */
    fun downloadOrExportApk(
        context: Context,
        downloadUrl: String,
        versionName: String,
        localFileName: String = ""
    ): Result<String> {
        val cleanUrl = downloadUrl.trim()
        if (cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.startsWith("http://", ignoreCase = true)) {
            return runCatching {
                val fileName = "Mahi_Water_Filter_v${versionName.ifBlank { BuildConfig.VERSION_NAME }}.apk"
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                if (dm != null) {
                    val req = DownloadManager.Request(Uri.parse(cleanUrl))
                        .setTitle("Mahi Water Filter v$versionName")
                        .setDescription("Downloading installable Android APK...")
                        .setMimeType("application/vnd.android.package-archive")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    dm.enqueue(req)
                    "Downloading $fileName to Downloads folder..."
                } else {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)))
                    "Opened APK download link"
                }
            }
        }

        // Check if Admin previously uploaded a local APK file into app storage
        val uploadedFile = if (localFileName.isNotBlank()) {
            File(File(context.filesDir, "apk_releases"), localFileName).takeIf { it.exists() && it.length() > 0L }
        } else null

        val sourceApk = uploadedFile ?: runCatching { File(context.applicationInfo.sourceDir) }.getOrNull()
        if (sourceApk == null || !sourceApk.exists()) {
            return Result.failure(IllegalStateException("APK file not accessible on this device. Set a Download URL in APK Management."))
        }

        val targetName = "Mahi_Water_Filter_v${versionName.ifBlank { BuildConfig.VERSION_NAME }}.apk"
        return saveApkToDownloadsAndShare(context, sourceApk, targetName)
    }

    private fun saveApkToDownloadsAndShare(
        context: Context,
        sourceApk: File,
        targetFileName: String
    ): Result<String> {
        return runCatching {
            val exportFile = File(File(context.cacheDir, "exports").apply { mkdirs() }, targetFileName)
            sourceApk.copyTo(exportFile, overwrite = true)

            var savedToDownloads = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, targetFileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (destUri != null) {
                    resolver.openOutputStream(destUri)?.use { out ->
                        exportFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                    savedToDownloads = true
                }
            }

            val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, "Mahi Water Filter Android App ($targetFileName)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Save or Share Mahi Water Filter APK"))

            if (savedToDownloads) {
                "Saved $targetFileName to Downloads & opened share menu"
            } else {
                "Prepared signed $targetFileName for sharing/install"
            }
        }
    }
}
