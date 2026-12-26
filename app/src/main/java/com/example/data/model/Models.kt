package com.example.data.model

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ShareMode { CLOUD, LOCAL_WIFI }

enum class UploadHostPreference(val label: String) {
    AUTO("Auto (Smart)"),
    CATBOX("Catbox / Litterbox"),
    GOFILE("Gofile.io"),
}

enum class AppTab { UPLOAD, APPS, LINKS }

enum class AppFilter { USER, SYSTEM, ALL }

enum class AppSortOrder { NAME, SIZE, UPDATED }

enum class LinkFilter { ALL, ACTIVE, EXPIRING, EXPIRED }

data class ExpirationConfig(
    val hours: Int = 24,
    val isUnlimited: Boolean = false,
) {
    val label: String
        get() = if (isUnlimited) "Unlimited" else if (hours == 1) "1 hr" else "$hours hrs"

    val shortLabel: String
        get() = if (isUnlimited) "∞" else "${hours}h"

    /**
     * Exact Litterbox retention tier supporting the custom expiration window.
     */
    fun litterboxTimeParam(): String = when {
        hours <= 1 -> "1h"
        hours <= 12 -> "12h"
        else -> "24h"
    }

    fun serverRetentionHours(): Int? = when {
        isUnlimited -> null
        hours <= 1 -> 1
        hours <= 12 -> 12
        else -> 24
    }

    fun expiryTimestampFrom(nowMs: Long): Long? =
        if (isUnlimited) null else nowMs + hours * 3_600_000L
}

data class InstalledApp(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val sizeBytes: Long,
    val isSystemApp: Boolean,
    val lastUpdateTime: Long,
) {
    val hasSplits: Boolean get() = splitSourceDirs.isNotEmpty()
    val totalBundleSizeBytes: Long
        get() = sizeBytes + splitSourceDirs.sumOf { path ->
            runCatching { java.io.File(path).length() }.getOrDefault(0L)
        }
}

sealed interface PackageSource {
    data class FromInstalledApp(val app: InstalledApp, val bundleSplits: Boolean = false) : PackageSource
    data class FromDocumentUri(
        val uri: Uri,
        val fileName: String,
        val appName: String,
        val packageName: String,
        val versionName: String,
        val sizeBytes: Long,
        val mimeType: String,
    ) : PackageSource
}

data class SelectedPackage(
    val source: PackageSource,
    val displayName: String,
    val packageName: String,
    val versionName: String,
    val fileName: String,
    val sizeBytes: Long,
    val hasSplits: Boolean = false,
    val bundleSplits: Boolean = false,
    val isApk: Boolean = true,
)

@Entity(tableName = "shared_links")
data class SharedLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val fileName: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val hostName: String,
    val shareMode: String, // "CLOUD" or "LOCAL_WIFI"
    val isUnlimited: Boolean,
    val customHours: Int,
    val serverRetentionHours: Int?, // null if unlimited or local wifi
    val createdAtMs: Long,
    val expiresAtMs: Long?, // null if unlimited
    val localToken: String? = null,
    val localSourcePath: String? = null,
    val downloadCount: Int = 0,
    val lastCheckAlive: Boolean? = null,
    val isManuallyStopped: Boolean = false,
) {
    fun isExpired(nowMs: Long): Boolean {
        if (isManuallyStopped) return true
        val exp = expiresAtMs ?: return false
        return nowMs >= exp
    }

    fun isExpiringSoon(nowMs: Long): Boolean {
        if (isExpired(nowMs) || isUnlimited) return false
        val exp = expiresAtMs ?: return false
        val remaining = exp - nowMs
        return remaining in 1..(2 * 3_600_000L)
    }

    val isLocalWifi: Boolean get() = shareMode == ShareMode.LOCAL_WIFI.name
}

data class UploadProgressState(
    val isActive: Boolean = false,
    val isPreparing: Boolean = false,
    val targetHost: String = "",
    val appName: String = "",
    val bytesUploaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesUploaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val percent: Int get() = (fraction * 100f).toInt().coerceIn(0, 100)

    val etaSeconds: Long?
        get() = if (speedBytesPerSec > 0L && totalBytes > bytesUploaded) {
            (totalBytes - bytesUploaded) / speedBytesPerSec
        } else null
}

data class LocalServerStatus(
    val isRunning: Boolean = false,
    val hostIp: String? = null,
    val port: Int = 8080,
    val activeFileCount: Int = 0,
)
