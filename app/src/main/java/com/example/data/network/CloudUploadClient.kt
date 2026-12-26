package com.example.data.network

import com.example.data.model.ExpirationConfig
import com.example.data.model.UploadHostPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class CloudUploadResult(
    val url: String,
    val hostName: String,
    val serverRetentionHours: Int?,
)

class CloudUploadClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val activeCall = AtomicReference<Call?>(null)

    fun cancelActiveUpload() {
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun uploadFile(
        file: File,
        displayFileName: String,
        expiry: ExpirationConfig,
        hostPreference: UploadHostPreference,
        onProgress: (bytesUploaded: Long, totalBytes: Long, speedBytesPerSec: Long, hostLabel: String) -> Unit,
    ): Result<CloudUploadResult> = withContext(Dispatchers.IO) {
        val catboxLimitBytes = 200L * 1024L * 1024L
        val litterboxLimitBytes = 1024L * 1024L * 1024L

        val attempts: List<UploadTarget> = when (hostPreference) {
            UploadHostPreference.CATBOX -> {
                if (expiry.isUnlimited) {
                    listOf(UploadTarget.CATBOX_PERMANENT, UploadTarget.GOFILE)
                } else {
                    listOf(UploadTarget.LITTERBOX, UploadTarget.GOFILE)
                }
            }

            UploadHostPreference.GOFILE -> {
                listOf(UploadTarget.GOFILE, if (expiry.isUnlimited) UploadTarget.CATBOX_PERMANENT else UploadTarget.LITTERBOX)
            }

            UploadHostPreference.AUTO -> {
                if (expiry.isUnlimited) {
                    if (file.length() <= catboxLimitBytes) {
                        listOf(UploadTarget.CATBOX_PERMANENT, UploadTarget.GOFILE)
                    } else {
                        listOf(UploadTarget.GOFILE)
                    }
                } else {
                    if (file.length() <= litterboxLimitBytes) {
                        listOf(UploadTarget.LITTERBOX, UploadTarget.GOFILE)
                    } else {
                        listOf(UploadTarget.GOFILE)
                    }
                }
            }
        }

        var lastError: Throwable? = null
        for (target in attempts) {
            val result = runCatching {
                when (target) {
                    UploadTarget.LITTERBOX -> uploadToLitterbox(file, displayFileName, expiry, onProgress)
                    UploadTarget.CATBOX_PERMANENT -> uploadToCatbox(file, displayFileName, onProgress)
                    UploadTarget.GOFILE -> uploadToGofile(file, displayFileName, onProgress)
                }
            }
            if (result.isSuccess) {
                activeCall.set(null)
                return@withContext result
            }
            val err = result.exceptionOrNull()
            // Do not fall back if the user explicitly cancelled the upload
            if (activeCall.get() == null || (err is IOException && err.message?.contains("Canceled", ignoreCase = true) == true)) {
                return@withContext Result.failure(err ?: IOException("Upload canceled"))
            }
            lastError = err
        }

        activeCall.set(null)
        Result.failure(lastError ?: IOException("All upload hosts failed. Check your internet connection."))
    }

    suspend fun checkLinkAlive(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "AppShare-Android/1.0")
                .build()
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) return@runCatching true
                if (resp.code == 405 || resp.code == 403) {
                    val getReq = Request.Builder()
                        .url(url)
                        .get()
                        .header("Range", "bytes=0-1")
                        .header("User-Agent", "AppShare-Android/1.0")
                        .build()
                    client.newCall(getReq).execute().use { getResp ->
                        return@runCatching getResp.code in 200..399
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun uploadToLitterbox(
        file: File,
        displayFileName: String,
        expiry: ExpirationConfig,
        onProgress: (Long, Long, Long, String) -> Unit,
    ): CloudUploadResult {
        val timeParam = expiry.litterboxTimeParam()
        val hostLabel = "Litterbox ($timeParam)"
        val mediaType = resolveMediaType(displayFileName)

        val fileBody = ProgressFileRequestBody(file, mediaType) { uploaded, total, speed ->
            onProgress(uploaded, total, speed, hostLabel)
        }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")
            .addFormDataPart("time", timeParam)
            .addFormDataPart("fileToUpload", displayFileName, fileBody)
            .build()

        val request = Request.Builder()
            .url("https://litterbox.catbox.moe/resources/internals/api.php")
            .header("User-Agent", "AppShare-Android/1.0")
            .post(requestBody)
            .build()

        val call = client.newCall(request)
        activeCall.set(call)
        call.execute().use { response ->
            val body = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful || !body.startsWith("https://")) {
                throw IOException("Litterbox upload failed (${response.code}): ${body.take(120)}")
            }
            return CloudUploadResult(
                url = body,
                hostName = "Litterbox",
                serverRetentionHours = expiry.serverRetentionHours(),
            )
        }
    }

    private fun uploadToCatbox(
        file: File,
        displayFileName: String,
        onProgress: (Long, Long, Long, String) -> Unit,
    ): CloudUploadResult {
        val hostLabel = "Catbox.moe"
        val mediaType = resolveMediaType(displayFileName)

        val fileBody = ProgressFileRequestBody(file, mediaType) { uploaded, total, speed ->
            onProgress(uploaded, total, speed, hostLabel)
        }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")
            .addFormDataPart("fileToUpload", displayFileName, fileBody)
            .build()

        val request = Request.Builder()
            .url("https://catbox.moe/user/api.php")
            .header("User-Agent", "AppShare-Android/1.0")
            .post(requestBody)
            .build()

        val call = client.newCall(request)
        activeCall.set(call)
        call.execute().use { response ->
            val body = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful || !body.startsWith("https://")) {
                throw IOException("Catbox upload failed (${response.code}): ${body.take(120)}")
            }
            return CloudUploadResult(
                url = body,
                hostName = "Catbox.moe",
                serverRetentionHours = null,
            )
        }
    }

    private fun uploadToGofile(
        file: File,
        displayFileName: String,
        onProgress: (Long, Long, Long, String) -> Unit,
    ): CloudUploadResult {
        val hostLabel = "Gofile.io"
        val mediaType = resolveMediaType(displayFileName)

        val fileBody = ProgressFileRequestBody(file, mediaType) { uploaded, total, speed ->
            onProgress(uploaded, total, speed, hostLabel)
        }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", displayFileName, fileBody)
            .build()

        val request = Request.Builder()
            .url("https://upload.gofile.io/uploadfile")
            .header("User-Agent", "AppShare-Android/1.0")
            .post(requestBody)
            .build()

        val call = client.newCall(request)
        activeCall.set(call)
        call.execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Gofile upload failed (${response.code})")
            }
            val json = JSONObject(raw)
            if (json.optString("status") != "ok") {
                throw IOException("Gofile rejected upload: ${json.optString("status")}")
            }
            val data = json.optJSONObject("data") ?: throw IOException("Missing Gofile response data")
            val downloadPage = data.optString("downloadPage")
            if (!downloadPage.startsWith("http")) {
                throw IOException("Gofile did not return a download link")
            }
            return CloudUploadResult(
                url = downloadPage,
                hostName = "Gofile.io",
                serverRetentionHours = null,
            )
        }
    }

    private fun resolveMediaType(fileName: String): MediaType? = when {
        fileName.endsWith(".apk", ignoreCase = true) -> "application/vnd.android.package-archive".toMediaTypeOrNull()
        fileName.endsWith(".zip", ignoreCase = true) -> "application/zip".toMediaTypeOrNull()
        else -> "application/octet-stream".toMediaTypeOrNull()
    }

    private enum class UploadTarget { LITTERBOX, CATBOX_PERMANENT, GOFILE }

    private class ProgressFileRequestBody(
        private val file: File,
        private val contentType: MediaType?,
        private val onProgress: (uploaded: Long, total: Long, speedBytesPerSec: Long) -> Unit,
    ) : RequestBody() {

        override fun contentType(): MediaType? = contentType

        override fun contentLength(): Long = file.length()

        override fun writeTo(sink: BufferedSink) {
            val total = file.length()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var uploaded = 0L
            val startTimeMs = System.currentTimeMillis()
            var lastEmitMs = 0L

            FileInputStream(file).use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    sink.write(buffer, 0, read)
                    uploaded += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L || uploaded == total) {
                        val elapsedSec = ((now - startTimeMs).coerceAtLeast(1L)) / 1000.0
                        val speed = (uploaded / elapsedSec).toLong()
                        onProgress(uploaded, total, speed)
                        lastEmitMs = now
                    }
                }
            }
        }

        companion object {
            private const val DEFAULT_BUFFER_SIZE = 32 * 1024
        }
    }
}
