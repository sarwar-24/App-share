package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.data.model.InstalledApp
import com.example.data.model.PackageSource
import com.example.data.model.SelectedPackage
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class InstalledAppsRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val iconCache = ConcurrentHashMap<String, Bitmap>()

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val result = ArrayList<InstalledApp>(resolveInfos.size)

        for (info in resolveInfos) {
            val pkgName = info.activityInfo?.packageName ?: continue
            if (!seenPackages.add(pkgName)) continue
            if (pkgName == context.packageName) continue

            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkgName, 0)
                }
            }.getOrNull() ?: continue

            val appInfo = pkgInfo.applicationInfo ?: continue
            val sourceDir = appInfo.sourceDir ?: continue
            val baseFile = File(sourceDir)
            if (!baseFile.exists()) continue

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkgName)
            val versionName = pkgInfo.versionName ?: "1.0"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val splits = appInfo.splitSourceDirs?.filter { File(it).exists() } ?: emptyList()

            result.add(
                InstalledApp(
                    packageName = pkgName,
                    appName = label,
                    versionName = versionName,
                    versionCode = versionCode,
                    sourceDir = sourceDir,
                    splitSourceDirs = splits,
                    sizeBytes = baseFile.length(),
                    isSystemApp = isSystem,
                    lastUpdateTime = pkgInfo.lastUpdateTime,
                )
            )
        }

        result.sortedBy { it.appName.lowercase() }
    }

    suspend fun loadAppIcon(packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        iconCache[packageName]?.let { return@withContext it }
        val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull() ?: return@withContext null
        val bitmap = drawableToBitmap(drawable, 128)
        iconCache[packageName] = bitmap
        bitmap
    }

    suspend fun inspectDocumentUri(uri: Uri): SelectedPackage? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "package.apk"
        var fileSize = -1L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSize = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val isApk = displayName.endsWith(".apk", ignoreCase = true) ||
            mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)

        var parsedAppName = displayName.substringBeforeLast('.')
        var parsedPackageName = ""
        var parsedVersion = ""

        if (isApk) {
            val tempFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.apk")
            runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                if (fileSize <= 0L) fileSize = tempFile.length()

                val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
                }

                if (archiveInfo != null) {
                    archiveInfo.applicationInfo?.let { appInfo ->
                        appInfo.sourceDir = tempFile.absolutePath
                        appInfo.publicSourceDir = tempFile.absolutePath
                        parsedAppName = runCatching { pm.getApplicationLabel(appInfo).toString() }
                            .getOrDefault(parsedAppName)
                        val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
                        if (icon != null && archiveInfo.packageName != null) {
                            iconCache[archiveInfo.packageName] = drawableToBitmap(icon, 128)
                        }
                    }
                    parsedPackageName = archiveInfo.packageName ?: ""
                    parsedVersion = archiveInfo.versionName ?: ""
                }
            }
            tempFile.delete()
        } else if (fileSize <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) fileSize = afd.length
                }
            }
        }

        val safeFileName = if (isApk) {
            FormatUtils.sanitizeFileName(displayName, "apk")
        } else {
            displayName.ifBlank { "shared_file" }
        }

        SelectedPackage(
            source = PackageSource.FromDocumentUri(
                uri = uri,
                fileName = safeFileName,
                appName = parsedAppName,
                packageName = parsedPackageName,
                versionName = parsedVersion,
                sizeBytes = fileSize.coerceAtLeast(0L),
                mimeType = mimeType,
            ),
            displayName = parsedAppName,
            packageName = parsedPackageName,
            versionName = parsedVersion,
            fileName = safeFileName,
            sizeBytes = fileSize.coerceAtLeast(0L),
            hasSplits = false,
            bundleSplits = false,
            isApk = isApk,
        )
    }

    /**
     * Materializes the selected package into a readable cache File ready for uploading or Wi-Fi serving.
     * For split APKs with [bundleSplits] enabled, packages base.apk + all splits into a single .zip archive.
     */
    suspend fun prepareUploadFile(pkg: SelectedPackage): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "shared_apks").apply {
            mkdirs()
            // Clean up old staged files older than 2 hours to keep cache lean
            listFiles()?.forEach { f ->
                if (System.currentTimeMillis() - f.lastModified() > 2 * 3_600_000L) {
                    f.delete()
                }
            }
        }

        when (val src = pkg.source) {
            is PackageSource.FromInstalledApp -> {
                val app = src.app
                if (pkg.bundleSplits && app.hasSplits) {
                    val zipName = FormatUtils.sanitizeFileName("${app.appName}_v${app.versionName}_bundle", "zip")
                    val outZip = File(outDir, "${System.currentTimeMillis()}_$zipName")
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
                        zos.setLevel(Deflater.BEST_SPEED)
                        addFileToZip(zos, File(app.sourceDir), "base.apk")
                        app.splitSourceDirs.forEach { splitPath ->
                            val splitFile = File(splitPath)
                            if (splitFile.exists()) {
                                addFileToZip(zos, splitFile, splitFile.name)
                            }
                        }
                    }
                    outZip
                } else {
                    val apkName = FormatUtils.sanitizeFileName("${app.appName}_v${app.versionName}", "apk")
                    val outApk = File(outDir, "${System.currentTimeMillis()}_$apkName")
                    File(app.sourceDir).copyTo(outApk, overwrite = true)
                    outApk
                }
            }

            is PackageSource.FromDocumentUri -> {
                val outFile = File(outDir, "${System.currentTimeMillis()}_${src.fileName}")
                context.contentResolver.openInputStream(src.uri)?.use { input ->
                    BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Cannot read selected file from storage.")
                outFile
            }
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        val entry = ZipEntry(entryName)
        zos.putNextEntry(entry)
        BufferedInputStream(FileInputStream(file), 64 * 1024).use { bis ->
            bis.copyTo(zos, bufferSize = 64 * 1024)
        }
        zos.closeEntry()
    }

    private fun drawableToBitmap(drawable: Drawable, targetSize: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, targetSize, targetSize, true)
        }
        val bitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, targetSize, targetSize)
        drawable.draw(canvas)
        return bitmap
    }
}
