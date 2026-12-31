package com.example.data.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

sealed class ApkInstallLaunchResult {
    data object LaunchedInstaller : ApkInstallLaunchResult()
    data object RequestedUnknownSourcesPermission : ApkInstallLaunchResult()
    data class Failed(val message: String) : ApkInstallLaunchResult()
}

object ApkInstaller {

    private const val UPDATES_DIR_NAME = "updates"
    private const val LATEST_APK_FILE_NAME = "TScanner-latest.apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun getTargetApkFile(context: Context): File {
        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        return File(updatesDir, LATEST_APK_FILE_NAME)
    }

    fun formatBytesInMb(bytes: Long): String {
        val mb = bytes.coerceAtLeast(0L).toDouble() / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.2f", mb)
    }

    fun formatProgressMb(downloadedBytes: Long, totalBytes: Long): String {
        val downloadedMb = formatBytesInMb(downloadedBytes)
        return if (totalBytes > 0L) {
            "$downloadedMb / ${formatBytesInMb(totalBytes)} MB"
        } else {
            "$downloadedMb MB"
        }
    }

    fun launchInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkInstallLaunchResult.Failed("გადმოწერილი APK ფაილი ვერ მოიძებნა.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return runCatching {
                val permissionIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permissionIntent)
                ApkInstallLaunchResult.RequestedUnknownSourcesPermission
            }.getOrElse { err ->
                ApkInstallLaunchResult.Failed(
                    err.localizedMessage ?: "უცნობი წყაროებიდან ინსტალაციის ნებართვის გახსნა ვერ მოხერხდა."
                )
            }
        }

        return runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            ApkInstallLaunchResult.LaunchedInstaller
        }.getOrElse { err ->
            ApkInstallLaunchResult.Failed(
                err.localizedMessage ?: "APK ინსტალატორის გაშვება ვერ მოხერხდა."
            )
        }
    }
}
