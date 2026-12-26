package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.SharedLinkEntity
import java.io.File

object ShareUtils {
    fun copyLink(context: Context, url: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("App Share Link", url))
    }

    fun shareLinkText(context: Context, link: SharedLinkEntity) {
        val expiryNote = if (link.isUnlimited) {
            "Expiry: Unlimited"
        } else {
            link.expiresAtMs?.let { "Expires: ${FormatUtils.formatDateTime(it)}" } ?: "Expiry: ${link.customHours}h"
        }
        val shareText = buildString {
            append("${link.appName}")
            if (link.versionName.isNotBlank()) append(" (v${link.versionName})")
            append("\nSize: ${FormatUtils.formatBytes(link.sizeBytes)}")
            append("\n$expiryNote")
            append("\n\nDownload Link:\n${link.downloadUrl}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Download ${link.appName}")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${link.appName} link"))
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareQrImage(context: Context, uri: Uri, appName: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Scan to download $appName")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share QR Code"))
        }.onFailure {
            Toast.makeText(context, "Unable to share QR image", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareLocalApkFile(context: Context, apkFile: File, displayName: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, displayName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $displayName APK"))
        }.onFailure {
            Toast.makeText(context, "Unable to share APK file", Toast.LENGTH_SHORT).show()
        }
    }
}
