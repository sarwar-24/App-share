package com.example.data.network

import com.example.data.model.LocalServerStatus
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class HostedFileEntry(
    val token: String,
    val appName: String,
    val versionName: String,
    val fileName: String,
    val file: File,
    val expiresAtMs: Long?, // null = unlimited while server runs
)

class LocalWifiServer(
    private val onFileDownloaded: (token: String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hostedFiles = ConcurrentHashMap<String, HostedFileEntry>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var currentPort: Int = 8080

    private val _status = MutableStateFlow(LocalServerStatus())
    val status: StateFlow<LocalServerStatus> = _status.asStateFlow()

    fun registerFile(
        appName: String,
        versionName: String,
        fileName: String,
        file: File,
        expiresAtMs: Long?,
    ): Result<Pair<String, String>> {
        val ip = findLocalIpv4Address()
            ?: return Result.failure(IllegalStateException("Connect to Wi-Fi or enable Hotspot first."))

        if (!ensureServerRunning()) {
            return Result.failure(IllegalStateException("Could not open a local server port."))
        }

        val token = UUID.randomUUID().toString().replace("-", "").take(10)
        hostedFiles[token] = HostedFileEntry(
            token = token,
            appName = appName,
            versionName = versionName,
            fileName = fileName,
            file = file,
            expiresAtMs = expiresAtMs,
        )
        updateStatus(ip)
        val landingUrl = "http://$ip:$currentPort/$token"
        return Result.success(token to landingUrl)
    }

    fun removeToken(token: String) {
        hostedFiles.remove(token)
        if (hostedFiles.isEmpty()) {
            stop()
        } else {
            updateStatus(findLocalIpv4Address())
        }
    }

    fun stop() {
        hostedFiles.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        _status.value = LocalServerStatus(isRunning = false, hostIp = null, port = currentPort, activeFileCount = 0)
    }

    fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            interfaces
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { addr ->
                    !addr.isLoopbackAddress && addr.hostAddress?.startsWith("127.") != true
                }
                ?.hostAddress
        }.getOrNull()
    }

    private fun ensureServerRunning(): Boolean {
        if (serverSocket != null && serverSocket?.isClosed == false) return true
        for (port in 8080..8092) {
            val created = runCatching { ServerSocket(port) }.getOrNull()
            if (created != null) {
                serverSocket = created
                currentPort = port
                startAcceptLoop(created)
                return true
            }
        }
        return false
    }

    private fun startAcceptLoop(socket: ServerSocket) {
        scope.launch {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                scope.launch { handleClient(client) }
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            runCatching {
                sock.soTimeout = 15_000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val path = parts[1].substringBefore("?").trimEnd('/')

                // Consume headers
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                }

                val out = BufferedOutputStream(sock.getOutputStream())
                when {
                    path.startsWith("/download/") -> {
                        val token = path.removePrefix("/download/")
                        serveDownload(out, token)
                    }
                    path.length >= 2 -> {
                        val token = path.removePrefix("/")
                        serveLandingPage(out, token)
                    }
                    else -> {
                        sendTextResponse(out, 200, "OK", "text/plain", "App Share Local Server is running.")
                    }
                }
                out.flush()
            }
        }
    }

    private fun serveLandingPage(out: BufferedOutputStream, token: String) {
        val entry = hostedFiles[token]
        if (entry == null || !entry.file.exists()) {
            sendTextResponse(
                out,
                404,
                "Not Found",
                "text/html; charset=utf-8",
                buildSimplePage("Link Not Found", "This App Share link is invalid or has been stopped."),
            )
            return
        }

        val now = System.currentTimeMillis()
        if (entry.expiresAtMs != null && now >= entry.expiresAtMs) {
            sendTextResponse(
                out,
                410,
                "Gone",
                "text/html; charset=utf-8",
                buildSimplePage("Link Expired", "This share link has passed its expiration time."),
            )
            return
        }

        val expiryLabel = entry.expiresAtMs?.let {
            "Expires ${FormatUtils.formatDateTime(it)}"
        } ?: "Unlimited while server is active"

        val safeAppName = escapeHtml(entry.appName)
        val safeVersion = escapeHtml(entry.versionName.ifBlank { "1.0" })
        val safeSize = FormatUtils.formatBytes(entry.file.length())

        val html = """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>$safeAppName - App Share</title>
              <style>
                body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:#090E1A;color:#F1F5F9;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px;box-sizing:border-box}
                .card{background:#111829;border:1px solid #1E293B;border-radius:24px;padding:32px;max-width:420px;width:100%;text-align:center;box-shadow:0 24px 64px rgba(0,0,0,.45)}
                .badge{display:inline-block;padding:6px 14px;border-radius:999px;background:#0F3B3A;color:#2DD4BF;font-size:12px;font-weight:700;letter-spacing:.4px;margin-bottom:16px}
                h1{margin:0 0 8px;font-size:26px;font-weight:800}
                .meta{color:#94A3B8;font-size:14px;margin-bottom:24px}
                .btn{display:block;width:100%;box-sizing:border-box;background:#2563EB;color:#fff;text-decoration:none;padding:16px;border-radius:14px;font-size:16px;font-weight:700}
                .btn:hover{background:#1D4ED8}
                .foot{margin-top:18px;color:#64748B;font-size:12px}
              </style>
            </head>
            <body>
              <div class="card">
                <div class="badge">APP SHARE • LOCAL WI-FI</div>
                <h1>$safeAppName</h1>
                <div class="meta">Version $safeVersion &bull; $safeSize<br/>$expiryLabel</div>
                <a class="btn" href="/download/$token">Download ${escapeHtml(entry.fileName)}</a>
                <div class="foot">Direct high-speed transfer over your local network</div>
              </div>
            </body>
            </html>
        """.trimIndent()

        sendTextResponse(out, 200, "OK", "text/html; charset=utf-8", html)
    }

    private fun serveDownload(out: BufferedOutputStream, token: String) {
        val entry = hostedFiles[token]
        if (entry == null || !entry.file.exists()) {
            sendTextResponse(out, 404, "Not Found", "text/plain", "File not found or stopped.")
            return
        }
        val now = System.currentTimeMillis()
        if (entry.expiresAtMs != null && now >= entry.expiresAtMs) {
            sendTextResponse(out, 410, "Gone", "text/plain", "This link has expired.")
            return
        }

        val file = entry.file
        val mime = if (entry.fileName.endsWith(".apk", ignoreCase = true)) {
            "application/vnd.android.package-archive"
        } else if (entry.fileName.endsWith(".zip", ignoreCase = true)) {
            "application/zip"
        } else {
            "application/octet-stream"
        }
        val encodedName = URLEncoder.encode(entry.fileName, "UTF-8").replace("+", "%20")
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Content-Disposition: attachment; filename=\"${entry.fileName}\"; filename*=UTF-8''$encodedName\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                out.write(buf, 0, read)
            }
        }
        onFileDownloaded(token)
    }

    private fun sendTextResponse(
        out: BufferedOutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $reason\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bytes)
    }

    private fun buildSimplePage(title: String, message: String): String = """
        <!doctype html><html><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
        <title>$title</title><style>body{font-family:system-ui,sans-serif;background:#090E1A;color:#F1F5F9;display:flex;min-height:100vh;align-items:center;justify-content:center;text-align:center;padding:24px}</style></head>
        <body><div><h1>${escapeHtml(title)}</h1><p style="color:#94A3B8">${escapeHtml(message)}</p></div></body></html>
    """.trimIndent()

    private fun escapeHtml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun updateStatus(ip: String?) {
        _status.value = LocalServerStatus(
            isRunning = serverSocket != null && serverSocket?.isClosed == false,
            hostIp = ip,
            port = currentPort,
            activeFileCount = hostedFiles.size,
        )
    }
}
