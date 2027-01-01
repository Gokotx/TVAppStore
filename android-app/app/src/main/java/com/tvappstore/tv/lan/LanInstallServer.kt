package com.tvappstore.tv.lan

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Minimal dependency-free HTTP/1.1 server for "Scan to Install".
 *
 * Serves a self-contained mobile page under an unguessable token path and accepts APK uploads
 * or download-URL submissions from phones on the same LAN. Every response closes the
 * connection, request bodies are streamed with hard limits and mutation endpoints require the
 * custom header (plus same-origin when the browser sends Origin), which keeps cross-site pages
 * from driving the TV's installer.
 */
class LanInstallServer(
    private val manager: LanInstallManager,
    private val token: String,
) {
    companion object {
        private const val PREFERRED_PORT_START = 8765
        private const val PREFERRED_PORT_COUNT = 12
        private const val MAX_REQUEST_LINE = 2048
        private const val MAX_HEADER_LINE = 4096
        private const val MAX_HEADER_BYTES = 16384
        private const val MAX_HEADERS = 64
        private const val MAX_CONNECTIONS = 24
        private const val READ_TIMEOUT_MS = 20_000
        private const val UPLOAD_READ_TIMEOUT_MS = 60_000
        private const val PROGRESS_INTERVAL_MS = 200L
        private const val LAN_HEADER = "x-tvappstore-lan"
        private const val CONTENT_SECURITY_POLICY =
            "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; " +
                "connect-src 'self'; img-src data:; form-action 'none'; base-uri 'none'; " +
                "frame-ancestors 'none'"
    }

    private data class Request(
        val method: String,
        val target: String,
        val version: String,
        val headers: Map<String, String>,
        val contentLength: Long?,
    )

    private class BadRequest(message: String) : Exception(message)

    private val connectionIds = AtomicInteger(0)
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "lan-install-http-" + connectionIds.incrementAndGet()).apply {
            isDaemon = true
        }
    }

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val isRunning: Boolean
        get() = running

    fun start(): Int? {
        if (running) return serverSocket?.localPort
        val socket = tryBind() ?: return null
        serverSocket = socket
        running = true
        acceptThread = thread(start = true, isDaemon = true, name = "lan-install-accept") {
            acceptLoop(socket)
        }
        return socket.localPort
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
        sockets.forEach { runCatching { it.close() } }
        sockets.clear()
        runCatching { executor.shutdownNow() }
    }

    private fun tryBind(): ServerSocket? {
        for (offset in 0 until PREFERRED_PORT_COUNT) {
            val socket = bindPort(PREFERRED_PORT_START + offset)
            if (socket != null) return socket
        }
        return bindPort(0)
    }

    private fun bindPort(port: Int): ServerSocket? = runCatching {
        ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(port), 32)
        }
    }.getOrNull()

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running) break
                continue
            }
            if (!running) {
                runCatching { client.close() }
                break
            }
            if (sockets.size >= MAX_CONNECTIONS) {
                runCatching { client.close() }
                continue
            }
            sockets.add(client)
            val submitted = runCatching {
                executor.execute {
                    try {
                        handleConnection(client)
                    } finally {
                        sockets.remove(client)
                        runCatching { client.close() }
                    }
                }
            }.isSuccess
            if (!submitted) {
                sockets.remove(client)
                runCatching { client.close() }
            }
        }
    }

    private fun handleConnection(client: Socket) {
        try {
            client.soTimeout = READ_TIMEOUT_MS
            client.tcpNoDelay = true
            val input = BufferedInputStream(client.getInputStream())
            val request = try {
                readRequest(input) ?: return
            } catch (_: BadRequest) {
                sendText(client, 400, "Bad Request")
                return
            }
            route(client, input, request)
        } catch (_: IOException) {
            // Client went away or the server stopped; nothing to report.
        } catch (_: Exception) {
            runCatching { sendText(client, 500, "Internal Server Error") }
        }
    }

    private fun readRequest(input: InputStream): Request? {
        val requestLine = readLine(input, MAX_REQUEST_LINE) ?: return null
        if (requestLine.isEmpty()) throw BadRequest("empty request line")
        val parts = requestLine.split(' ')
        if (parts.size != 3) throw BadRequest("malformed request line")
        val method = parts[0]
        val target = parts[1]
        val version = parts[2]
        if (!version.startsWith("HTTP/1.")) throw BadRequest("unsupported version")
        if (method.isEmpty() || method.length > 16 || method.any { !it.isLetter() }) {
            throw BadRequest("bad method")
        }
        if (target.isEmpty() || target.length > MAX_REQUEST_LINE || target[0] != '/' ||
            target.startsWith("//") || '#' in target
        ) {
            throw BadRequest("bad target")
        }
        val headers = LinkedHashMap<String, String>()
        var headerBytes = 0
        while (true) {
            val line = readLine(input, MAX_HEADER_LINE) ?: throw BadRequest("truncated headers")
            if (line.isEmpty()) break
            headerBytes += line.length + 2
            if (headerBytes > MAX_HEADER_BYTES || headers.size >= MAX_HEADERS) {
                throw BadRequest("headers too large")
            }
            if (line[0] == ' ' || line[0] == '\t') throw BadRequest("folded header")
            val colon = line.indexOf(':')
            if (colon <= 0) throw BadRequest("bad header")
            val name = line.substring(0, colon)
            if (!name.all { it.isLetterOrDigit() || it in "!#$%&'*+-.^_`|~" }) {
                throw BadRequest("bad header name")
            }
            val value = line.substring(colon + 1).trim()
            if (value.any { it.code < 0x20 && it != '\t' || it.code == 0x7F }) {
                throw BadRequest("bad header value")
            }
            val lower = name.lowercase(Locale.ROOT)
            if (headers.containsKey(lower)) throw BadRequest("duplicate header")
            headers[lower] = value
        }
        if (headers.containsKey("transfer-encoding")) {
            throw BadRequest("chunked not supported")
        }
        val rawLength = headers["content-length"]
        val contentLength = when (rawLength) {
            null -> null
            else -> {
                if (rawLength.isEmpty() || rawLength.length > 18 ||
                    !rawLength.all { it.isDigit() }
                ) {
                    throw BadRequest("bad content length")
                }
                rawLength.toLongOrNull() ?: throw BadRequest("bad content length")
            }
        }
        return Request(method, target, version, headers, contentLength)
    }

    private fun readLine(input: InputStream, maxLength: Int): String? {
        val out = ByteArrayOutputStream()
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b < 0) {
                if (!sawAny) return null
                throw BadRequest("unterminated line")
            }
            sawAny = true
            if (b == '\n'.code) break
            if (b == '\r'.code) continue
            if (out.size() >= maxLength) throw BadRequest("line too long")
            out.write(b)
        }
        val bytes = out.toByteArray()
        for (b in bytes) {
            val code = b.toInt() and 0xFF
            if (code < 0x20 && code != 0x09 || code == 0x7F) {
                throw BadRequest("control character")
            }
        }
        return String(bytes, StandardCharsets.ISO_8859_1)
    }

    private fun route(client: Socket, input: InputStream, request: Request) {
        val hostHeader = request.headers["host"]
        if (hostHeader.isNullOrBlank() || hostHeader.length > 255 ||
            hostHeader.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }
        ) {
            sendText(client, 400, "Bad Host")
            return
        }
        val target = request.target
        val question = target.indexOf('?')
        val path = if (question >= 0) target.substring(0, question) else target
        val query = if (question >= 0) target.substring(question + 1) else ""
        val baseSuffix = "/s/" + token
        val basePath = baseSuffix + "/"
        if (!constantTimeEquals(path, basePath) && !path.startsWith(basePath)) {
            if (constantTimeEquals(path, baseSuffix)) {
                sendRedirect(client, 308, basePath)
            } else {
                sendText(client, 404, "Not Found")
            }
            return
        }
        val relative = path.removePrefix(basePath)
        when (relative) {
            "" -> {
                if (request.method != "GET" && request.method != "HEAD") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                sendResponse(
                    client,
                    statusCode = 200,
                    contentType = "text/html; charset=utf-8",
                    body = manager.pageHtml().toByteArray(StandardCharsets.UTF_8),
                    isHead = request.method == "HEAD",
                    csp = CONTENT_SECURITY_POLICY,
                )
                if (request.method == "GET") manager.markPageOpened(token)
            }
            "api/status" -> {
                if (request.method != "GET") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                sendJson(client, 200, manager.statusJson())
            }
            "api/upload" -> {
                if (request.method != "POST") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                if (!authorizeMutation(request, hostHeader)) {
                    sendJson(client, 403, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
                    return
                }
                handleUpload(client, input, request, query)
            }
            "api/url" -> {
                if (request.method != "POST") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                if (!authorizeMutation(request, hostHeader)) {
                    sendJson(client, 403, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
                    return
                }
                handleUrl(client, input, request)
            }
            "api/resolve" -> {
                if (request.method != "POST") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                if (!authorizeMutation(request, hostHeader)) {
                    sendJson(client, 403, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
                    return
                }
                handleResolve(client, input, request)
            }
            "api/install" -> {
                if (request.method != "POST") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                if (!authorizeMutation(request, hostHeader)) {
                    sendJson(client, 403, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
                    return
                }
                handleInstall(client, input, request)
            }
            "api/cancel" -> {
                if (request.method != "POST") {
                    sendText(client, 405, "Method Not Allowed")
                    return
                }
                if (!authorizeMutation(request, hostHeader)) {
                    sendJson(client, 403, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
                    return
                }
                handleCancel(client, input, request)
            }
            else -> sendText(client, 404, "Not Found")
        }
    }

    private fun authorizeMutation(request: Request, hostHeader: String): Boolean {
        if (request.headers[LAN_HEADER] != "1") return false
        val origin = request.headers["origin"]
        if (origin != null) {
            val expected = "http://" + hostHeader
            if (!origin.equals(expected, ignoreCase = true)) return false
        }
        val site = request.headers["sec-fetch-site"]
        if (site != null && site != "same-origin" && site != "none") return false
        return true
    }

    private fun handleUpload(client: Socket, input: InputStream, request: Request, query: String) {
        val contentLength = request.contentLength
        if (contentLength == null) {
            sendText(client, 411, "Length Required")
            return
        }
        if (contentLength <= 0L) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.EMPTY_FILE))
            return
        }
        if (contentLength > LanInstallPolicy.MAX_APK_BYTES) {
            sendJson(client, 413, manager.errorResponseJson(LanInstallError.TOO_LARGE))
            return
        }
        val rawName = queryParameter(query, "name")
        val decodedName = rawName?.let { manager.decodeQueryValue(it) }
        if (decodedName.isNullOrBlank()) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.FILE_NOT_APK))
            return
        }
        when (val start = manager.beginUpload(decodedName, contentLength)) {
            is LanInstallManager.UploadStart.Rejected -> {
                sendJson(client, start.httpCode, manager.errorResponseJson(start.error))
            }
            is LanInstallManager.UploadStart.Ready -> {
                try {
                    client.soTimeout = UPLOAD_READ_TIMEOUT_MS
                    var received = 0L
                    var lastProgress = 0L
                    var interrupted = false
                    FileOutputStream(start.partFile).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (received < start.totalBytes) {
                            val want = minOf(buffer.size.toLong(), start.totalBytes - received).toInt()
                            val read = input.read(buffer, 0, want)
                            if (read < 0) {
                                interrupted = true
                                break
                            }
                            out.write(buffer, 0, read)
                            received += read
                            val now = System.currentTimeMillis()
                            if (now - lastProgress >= PROGRESS_INTERVAL_MS || received >= start.totalBytes) {
                                lastProgress = now
                                if (!manager.updateUploadProgress(start.uploadId, received)) {
                                    // Cancelled or superseded while receiving.
                                    out.flush()
                                    runCatching { start.partFile.delete() }
                                    return
                                }
                            }
                        }
                        out.flush()
                    }
                    if (interrupted) {
                        manager.finishUpload(start.uploadId, interrupted = true)
                        sendJson(client, 400, manager.errorResponseJson(LanInstallError.UPLOAD_INTERRUPTED))
                        return
                    }
                    manager.finishUpload(start.uploadId, interrupted = false)
                    sendJson(client, 200, manager.statusJson())
                } catch (_: IOException) {
                    manager.finishUpload(start.uploadId, interrupted = true)
                }
            }
        }
    }

    private fun handleUrl(client: Socket, input: InputStream, request: Request) {
        val contentLength = request.contentLength
        if (contentLength == null || contentLength <= 0L) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        if (contentLength > manager.maxJsonBody()) {
            sendJson(client, 413, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        val contentType = request.headers["content-type"].orEmpty().lowercase(Locale.ROOT)
        if (!contentType.startsWith("application/json")) {
            sendJson(client, 415, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        val body = readBody(input, contentLength.toInt())
        if (body == null) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        val url = runCatching {
            JSONObject(String(body, StandardCharsets.UTF_8)).optString("url", "")
        }.getOrNull()
        if (url.isNullOrBlank()) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.INVALID_URL))
            return
        }
        when (val result = manager.submitUrl(url)) {
            is LanInstallManager.SubmitResult.Accepted -> sendJson(client, 200, manager.statusJson())
            is LanInstallManager.SubmitResult.Rejected -> {
                sendJson(client, result.httpCode, manager.errorResponseJson(result.error))
            }
        }
    }

    private fun readJsonObject(input: InputStream, request: Request): JSONObject? {
        val contentLength = request.contentLength
        if (contentLength == null || contentLength <= 0L || contentLength > manager.maxJsonBody()) return null
        val contentType = request.headers["content-type"].orEmpty().lowercase(Locale.ROOT)
        if (!contentType.startsWith("application/json")) return null
        val body = readBody(input, contentLength.toInt()) ?: return null
        return runCatching { JSONObject(String(body, StandardCharsets.UTF_8)) }.getOrNull()
    }

    private fun handleResolve(client: Socket, input: InputStream, request: Request) {
        val json = readJsonObject(input, request)
        if (json == null) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        val url = json.optString("url", "").trim()
        if (url.isEmpty()) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.INVALID_URL))
            return
        }
        val result = manager.resolveUrl(url)
        sendJson(client, result.httpCode, result.json)
    }

    private fun handleInstall(client: Socket, input: InputStream, request: Request) {
        val json = readJsonObject(input, request)
        if (json == null) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        val url = json.optString("url", "").trim()
        if (url.isEmpty()) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.INVALID_URL))
            return
        }
        val title = json.optionalText("title")
        val version = json.optionalText("version")
        val sourceUrl = json.optionalText("sourceUrl")
        when (val result = manager.submitResolvedUrl(url, title, version, sourceUrl)) {
            is LanInstallManager.SubmitResult.Accepted -> sendJson(client, 200, manager.statusJson())
            is LanInstallManager.SubmitResult.Rejected -> {
                sendJson(client, result.httpCode, manager.errorResponseJson(result.error))
            }
        }
    }

    /** JSON null / missing / the literal string "null" all mean "not provided". */
    private fun JSONObject.optionalText(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val text = optString(key, "").trim()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text
    }

    private fun handleCancel(client: Socket, input: InputStream, request: Request) {
        val length = request.contentLength ?: 0L
        if (length !in 0L..manager.maxJsonBody().toLong()) {
            sendText(client, 413, "Payload Too Large")
            return
        }
        if (length > 0L && readBody(input, length.toInt()) == null) {
            sendJson(client, 400, manager.errorResponseJson(LanInstallError.BAD_REQUEST))
            return
        }
        manager.cancelActive()
        sendJson(client, 200, manager.statusJson())
    }

    private fun readBody(input: InputStream, length: Int): ByteArray? {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(bytes, offset, length - offset)
            if (read < 0) return null
            offset += read
        }
        return bytes
    }

    private fun queryParameter(query: String, key: String): String? {
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            val name = if (eq >= 0) part.substring(0, eq) else part
            if (name == key) return if (eq >= 0) part.substring(eq + 1) else ""
        }
        return null
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun sendJson(client: Socket, code: Int, json: String) {
        sendResponse(
            client,
            statusCode = code,
            contentType = "application/json; charset=utf-8",
            body = json.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun sendText(client: Socket, code: Int, text: String) {
        sendResponse(
            client,
            statusCode = code,
            contentType = "text/plain; charset=utf-8",
            body = text.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun sendRedirect(client: Socket, code: Int, location: String) {
        sendResponse(
            client,
            statusCode = code,
            contentType = "text/plain; charset=utf-8",
            body = ByteArray(0),
            extraHeaders = mapOf("Location" to location),
        )
    }

    private fun sendResponse(
        client: Socket,
        statusCode: Int,
        contentType: String,
        body: ByteArray,
        isHead: Boolean = false,
        csp: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val output: OutputStream = BufferedOutputStream(client.getOutputStream())
        val reason = when (statusCode) {
            200 -> "OK"
            308 -> "Permanent Redirect"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            411 -> "Length Required"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            500 -> "Internal Server Error"
            else -> "Error"
        }
        val header = StringBuilder()
        header.append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
        header.append("Content-Type: ").append(contentType).append("\r\n")
        header.append("Content-Length: ").append(body.size).append("\r\n")
        header.append("Connection: close\r\n")
        header.append("Cache-Control: no-store, max-age=0\r\n")
        header.append("Pragma: no-cache\r\n")
        header.append("X-Content-Type-Options: nosniff\r\n")
        header.append("Referrer-Policy: no-referrer\r\n")
        header.append("X-Frame-Options: DENY\r\n")
        header.append("Cross-Origin-Resource-Policy: same-origin\r\n")
        if (csp != null) {
            header.append("Content-Security-Policy: ").append(csp).append("\r\n")
        }
        for ((name, value) in extraHeaders) {
            header.append(name).append(": ").append(value).append("\r\n")
        }
        header.append("\r\n")
        output.write(header.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (!isHead && body.isNotEmpty()) output.write(body)
        output.flush()
    }
}
