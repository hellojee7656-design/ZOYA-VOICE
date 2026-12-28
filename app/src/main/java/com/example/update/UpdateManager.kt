package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed class UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class NotConfigured(val message: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Centralized HTTPS update checker with SHA-256 checksum & signing-certificate verification.
 * Always hands off installation to Android's official user-consented installer (never silent install).
 *
 * Expected JSON manifest format at owner-controlled HTTPS endpoint:
 * {
 *   "latestVersionCode": 2,
 *   "latestVersionName": "1.1",
 *   "releaseDate": "2026-12-28",
 *   "whatsNew": "Long-term encrypted memory & wake service",
 *   "bugFixes": "Improved weak-network retry handling",
 *   "isCritical": false,
 *   "apkUrl": "https://example.com/releases/zoya-v1.1.apk",
 *   "sha256Checksum": "<hex-sha256>"
 * }
 */
class UpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun checkForUpdates(manifestUrl: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanedUrl = manifestUrl.trim()
        if (cleanedUrl.isEmpty()) {
            return@withContext UpdateCheckResult.NotConfigured(
                "No centralized update endpoint configured yet. Add your HTTPS manifest URL below."
            )
        }
        if (!cleanedUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext UpdateCheckResult.Error("Update URL must use HTTPS for security.")
        }

        try {
            val request = Request.Builder()
                .url(cleanedUrl)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Update server returned HTTP ${response.code}.")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val remoteCode = json.optInt("latestVersionCode", 0)
                val remoteName = json.optString("latestVersionName").trim()
                val apkUrl = json.optString("apkUrl").trim()

                if (remoteCode <= 0 || remoteName.isEmpty()) {
                    return@withContext UpdateCheckResult.Error("Invalid update manifest format.")
                }

                if (remoteCode > BuildConfig.VERSION_CODE) {
                    UpdateCheckResult.Available(
                        AppUpdateInfo(
                            versionCode = remoteCode,
                            versionName = remoteName,
                            releaseDate = json.optString("releaseDate", "Latest"),
                            whatsNew = json.optString("whatsNew", "Performance improvements and new features."),
                            bugFixes = json.optString("bugFixes", "Stability improvements."),
                            isCritical = json.optBoolean("isCritical", false),
                            apkUrl = apkUrl,
                            sha256Checksum = json.optString("sha256Checksum", "").trim().lowercase()
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error("Could not reach update server. Check URL and internet connection.")
        }
    }

    suspend fun downloadVerifyAndPromptInstall(
        info: AppUpdateInfo,
        onProgress: (Float, String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!info.apkUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Update download URL must use HTTPS."))
        }

        try {
            onProgress(0.05f, "Connecting to update server...")
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "zoya_update_${info.versionCode}.apk")
            if (apkFile.exists()) apkFile.delete()

            val request = Request.Builder().url(info.apkUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download failed (HTTP ${response.code})."))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("Empty update response."))
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.90f)
                                onProgress(pct, "Downloading... ${(pct * 100).toInt()}%")
                            }
                        }
                    }
                }
            }

            // 1. Verify SHA-256 checksum if provided by manifest
            if (info.sha256Checksum.isNotBlank()) {
                onProgress(0.92f, "Verifying SHA-256 integrity...")
                val actualHash = computeSha256(apkFile)
                if (!actualHash.equals(info.sha256Checksum, ignoreCase = true)) {
                    apkFile.delete()
                    return@withContext Result.failure(SecurityException("Integrity check failed: checksum mismatch."))
                }
            }

            // 2. Verify APK package name and signing certificate match current installed app
            onProgress(0.96f, "Verifying digital signature...")
            val signatureValid = verifyPackageAndSignature(apkFile)
            if (!signatureValid) {
                apkFile.delete()
                return@withContext Result.failure(
                    SecurityException("Signature verification failed. Refusing to install unverified APK.")
                )
            }

            onProgress(1f, "Opening Android installer...")
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success("Verified update ready. Confirm installation on Android screen.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8 * 1024)
            var len: Int
            while (input.read(buf).also { len = it } != -1) {
                digest.update(buf, 0, len)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun verifyPackageAndSignature(apkFile: File): Boolean {
        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo: PackageInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
            if (archiveInfo.packageName != context.packageName) return false

            val installedInfo: PackageInfo = pm.getPackageInfo(context.packageName, flags)
            val installedSigs = extractSignatures(installedInfo)
            val archiveSigs = extractSignatures(archiveInfo)
            installedSigs.isNotEmpty() && installedSigs == archiveSigs
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignatures(info: PackageInfo): Set<String> {
        val rawSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners.orEmpty()
        } else {
            info.signatures.orEmpty()
        }
        return rawSigs.map { sig ->
            val md = MessageDigest.getInstance("SHA-256")
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
