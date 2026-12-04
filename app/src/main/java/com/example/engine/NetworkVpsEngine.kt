package com.example.engine

import com.example.model.NetworkInterfaceInfo
import com.example.model.NetworkStatus
import com.example.model.VpsLogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class NetworkVpsEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(NetworkStatus())
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val logIdCounter = AtomicLong(1L)

    suspend fun refreshNetworkInfo(): NetworkStatus = withContext(Dispatchers.IO) {
        val localIfaces = enumerateInterfaces()
        _status.update {
            it.copy(
                interfaces = localIfaces,
                isLoadingPublicIp = true,
                publicIpError = null
            )
        }

        val ipResult = fetchPublicIpDetails()
        _status.update { current ->
            ipResult.fold(
                onSuccess = { (ip, isp, loc) ->
                    current.copy(
                        publicIp = ip,
                        ispInfo = isp,
                        locationInfo = loc,
                        isLoadingPublicIp = false,
                        publicIpError = null,
                        interfaces = localIfaces
                    )
                },
                onFailure = { err ->
                    current.copy(
                        publicIp = "Unavailable",
                        ispInfo = "Offline / Restricted",
                        locationInfo = "—",
                        isLoadingPublicIp = false,
                        publicIpError = err.message ?: "Network error",
                        interfaces = localIfaces
                    )
                }
            )
        }
        _status.value
    }

    private fun enumerateInterfaces(): List<NetworkInterfaceInfo> {
        val list = mutableListOf<NetworkInterfaceInfo>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in ifaces) {
                val addrs = iface.inetAddresses.toList()
                val v4 = addrs.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
                val v6 = addrs.filterIsInstance<Inet6Address>().mapNotNull { it.hostAddress?.substringBefore('%') }
                if (v4.isNotEmpty() || v6.isNotEmpty()) {
                    list.add(
                        NetworkInterfaceInfo(
                            name = iface.name,
                            ipv4 = v4,
                            ipv6 = v6,
                            isUp = runCatching { iface.isUp }.getOrDefault(false)
                        )
                    )
                }
            }
        }
        return list.sortedBy { it.name }
    }

    private fun fetchPublicIpDetails(): Result<Triple<String, String, String>> = runCatching {
        val req = Request.Builder()
            .url("https://ipinfo.io/json")
            .header("User-Agent", "AetherShell/1.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val ip = json.optString("ip", "").ifBlank { error("Empty IP") }
                val org = json.optString("org", "Direct Carrier / ISP")
                val city = json.optString("city", "")
                val country = json.optString("country", "")
                val loc = listOf(city, country).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "Global" }
                return@runCatching Triple(ip, org, loc)
            }
        }

        // Fallback to ipify
        val fallbackReq = Request.Builder().url("https://api.ipify.org?format=json").build()
        httpClient.newCall(fallbackReq).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val ip = json.optString("ip", "").ifBlank { error("Empty IP") }
            Triple(ip, "Public Egress IPv4", "Verified via ipify")
        }
    }

    suspend fun executeCurl(args: List<String>): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (args.isEmpty()) error("Usage: curl [-I] [-X METHOD] [-H 'Key: Val'] [-d body] <url>")
            var method = "GET"
            var headOnly = false
            var verbose = false
            val headers = mutableMapOf<String, String>()
            var bodyData: String? = null
            var url: String? = null

            var i = 0
            while (i < args.size) {
                when (val a = args[i]) {
                    "-I", "--head" -> {
                        headOnly = true
                        method = "HEAD"
                    }
                    "-s", "--silent" -> Unit
                    "-v", "--verbose" -> verbose = true
                    "-X", "--request" -> {
                        i++
                        method = args.getOrNull(i)?.uppercase() ?: "GET"
                    }
                    "-H", "--header" -> {
                        i++
                        val h = args.getOrNull(i).orEmpty()
                        val idx = h.indexOf(':')
                        if (idx > 0) {
                            headers[h.substring(0, idx).trim()] = h.substring(idx + 1).trim()
                        }
                    }
                    "-d", "--data" -> {
                        i++
                        bodyData = args.getOrNull(i).orEmpty()
                        if (method == "GET") method = "POST"
                    }
                    else -> if (!a.startsWith("-")) url = a
                }
                i++
            }

            val targetUrl = url?.let {
                if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
            } ?: error("curl: no URL specified")

            val reqBody = bodyData?.toRequestBody(
                (headers["Content-Type"] ?: "application/json").toMediaTypeOrNull()
            )
            val builder = Request.Builder()
                .url(targetUrl)
                .headers(headers.toHeaders())
            if (method == "HEAD") {
                builder.head()
            } else if (method == "GET") {
                builder.get()
            } else {
                builder.method(method, reqBody ?: ByteArray(0).toRequestBody(null))
            }

            val out = mutableListOf<String>()
            httpClient.newCall(builder.build()).execute().use { resp ->
                if (verbose || headOnly) {
                    out.add("< HTTP/${resp.protocol} ${resp.code} ${resp.message}")
                    resp.headers.forEach { (k, v) -> out.add("< $k: $v") }
                    if (!headOnly) out.add("")
                }
                if (!headOnly) {
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isNotEmpty()) {
                        out.addAll(bodyStr.lines().take(200))
                    } else {
                        out.add("(empty body, HTTP ${resp.code})")
                    }
                }
            }
            out
        }
    }

    suspend fun resolveDns(host: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val addrs = InetAddress.getAllByName(host)
            addrs.map { "${it.hostName} -> ${it.hostAddress}" }
        }
    }

    data class NpmPackageMeta(
        val name: String,
        val version: String,
        val description: String,
        val license: String,
        val main: String,
        val tarballUrl: String,
        val dependenciesCount: Int
    )

    suspend fun fetchNpmPackage(pkgSpec: String): Result<NpmPackageMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = pkgSpec.trim()
            val (pkgName, requestedTag) = if (trimmed.startsWith("@")) {
                val slashIdx = trimmed.indexOf('/')
                val atAfterSlash = if (slashIdx > 0) trimmed.indexOf('@', slashIdx + 1) else -1
                if (atAfterSlash > 0) trimmed.substring(0, atAfterSlash) to trimmed.substring(atAfterSlash + 1)
                else trimmed to "latest"
            } else {
                val atIdx = trimmed.indexOf('@')
                if (atIdx > 0) trimmed.substring(0, atIdx) to trimmed.substring(atIdx + 1)
                else trimmed to "latest"
            }

            // Scoped packages do not support /latest endpoint directly on npmjs; query full manifest
            val url = if (pkgName.startsWith("@") || requestedTag != "latest") {
                "https://registry.npmjs.org/$pkgName"
            } else {
                "https://registry.npmjs.org/$pkgName/latest"
            }

            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "AetherShell-npm/10.4")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("npm ERR! 404 Not Found - GET $url (HTTP ${resp.code})")
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val versionObj = if (root.has("versions")) {
                    val distTags = root.optJSONObject("dist-tags")
                    val resolvedVer = if (requestedTag == "latest") {
                        distTags?.optString("latest", "") ?: ""
                    } else requestedTag
                    val versions = root.optJSONObject("versions")
                    versions?.optJSONObject(resolvedVer)
                        ?: versions?.keys()?.asSequence()?.lastOrNull()?.let { versions.optJSONObject(it) }
                        ?: root
                } else {
                    root
                }

                val dist = versionObj.optJSONObject("dist")
                val deps = versionObj.optJSONObject("dependencies")
                NpmPackageMeta(
                    name = versionObj.optString("name", pkgName),
                    version = versionObj.optString("version", "1.0.0"),
                    description = versionObj.optString("description", ""),
                    license = versionObj.optString("license", "MIT"),
                    main = versionObj.optString("main", "index.js"),
                    tarballUrl = dist?.optString("tarball", "") ?: "",
                    dependenciesCount = deps?.length() ?: 0
                )
            }
        }
    }

    fun startVpsServer(port: Int, serveDirectory: File): Result<Int> = runCatching {
        stopVpsServer()
        serveDirectory.mkdirs()
        val socket = ServerSocket(port)
        serverSocket = socket
        _status.update {
            it.copy(
                vpsRunning = true,
                vpsPort = port,
                vpsServeDir = serveDirectory.absolutePath
            )
        }
        serverJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handleHttpClient(client, serveDirectory) }
            }
        }
        port
    }

    fun stopVpsServer() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _status.update { it.copy(vpsRunning = false) }
    }

    private fun handleHttpClient(client: Socket, serveDir: File) {
        client.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val rawPath = (parts.getOrNull(1) ?: "/").substringBefore("?")
            val safePath = rawPath.replace("..", "")
            val out = sock.getOutputStream()

            val target = if (safePath == "/" || safePath.isEmpty()) {
                val idx = File(serveDir, "index.html")
                if (idx.exists()) idx else serveDir
            } else {
                File(serveDir, safePath.trimStart('/'))
            }

            val (statusCode, contentType, bodyBytes) = when {
                !target.exists() -> Triple(
                    404,
                    "text/plain; charset=utf-8",
                    "404 Not Found: $safePath".toByteArray()
                )
                target.isDirectory -> {
                    val items = target.listFiles()?.sortedBy { it.name }.orEmpty()
                    val links = items.joinToString("\n") { f ->
                        val slash = if (f.isDirectory) "/" else ""
                        "<li><a href=\"${safePath.trimEnd('/')}/${f.name}\">${f.name}$slash</a> (${f.length()} B)</li>"
                    }
                    val html = """
                        <!DOCTYPE html><html><head><meta charset="utf-8"><title>AetherShell HTTPd</title>
                        <style>body{font-family:monospace;background:#070B14;color:#E2E8F0;padding:24px;}a{color:#38F2FF;}</style>
                        </head><body><h2>Index of $safePath</h2><ul>$links</ul></body></html>
                    """.trimIndent()
                    Triple(200, "text/html; charset=utf-8", html.toByteArray())
                }
                else -> {
                    val mime = guessMime(target.name)
                    Triple(200, mime, target.readBytes())
                }
            }

            val header = buildString {
                append("HTTP/1.1 $statusCode ${if (statusCode == 200) "OK" else "Not Found"}\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Server: AetherShell-HTTPd/2.1\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(header.toByteArray())
            out.write(bodyBytes)
            out.flush()

            val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val log = VpsLogEntry(
                id = logIdCounter.getAndIncrement(),
                timestamp = timeFmt,
                method = method,
                path = safePath,
                statusCode = statusCode,
                remoteAddr = sock.inetAddress.hostAddress ?: "localhost"
            )
            _status.update { current ->
                current.copy(vpsLogs = (listOf(log) + current.vpsLogs).take(40))
            }
        }
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "js" -> "application/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "txt", "sh", "sql", "md", "py" -> "text/plain; charset=utf-8"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }
}
