package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume

data class JsExecutionResult(
    val stdout: List<String>,
    val returnValue: String?,
    val error: String?
)

class JsRuntimeEngine(private val context: Context) {

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    suspend fun evaluate(
        script: String,
        workingDir: String = context.filesDir.absolutePath
    ): JsExecutionResult = withContext(Dispatchers.Main) {
        val logs = mutableListOf<String>()
        val webView = WebView(context.applicationContext)
        webView.settings.javaScriptEnabled = true
        val cwdFile = File(workingDir)

        val bridge = object {
            @JavascriptInterface
            fun log(msg: String) {
                synchronized(logs) { logs.add(msg) }
            }

            @JavascriptInterface
            fun error(msg: String) {
                synchronized(logs) { logs.add("[error] $msg") }
            }

            @JavascriptInterface
            fun readFile(path: String): String {
                val f = resolveSafe(cwdFile, path)
                return if (f.exists() && f.isFile && f.canRead()) f.readText() else ""
            }

            @JavascriptInterface
            fun writeFile(path: String, data: String): Boolean {
                val f = resolveSafe(cwdFile, path)
                return runCatching {
                    f.parentFile?.mkdirs()
                    f.writeText(data)
                    true
                }.getOrDefault(false)
            }

            @JavascriptInterface
            fun exists(path: String): Boolean = resolveSafe(cwdFile, path).exists()

            @JavascriptInterface
            fun listDir(path: String): String {
                val f = resolveSafe(cwdFile, path)
                val names = f.listFiles()?.map { it.name }.orEmpty()
                return JSONArray(names).toString()
            }
        }
        webView.addJavascriptInterface(bridge, "AetherBridge")

        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val wrappedScript = """
            (function() {
                const console = {
                    log: (...args) => AetherBridge.log(args.map(a => typeof a === 'object' ? JSON.stringify(a) : String(a)).join(' ')),
                    info: (...args) => AetherBridge.log(args.map(a => typeof a === 'object' ? JSON.stringify(a) : String(a)).join(' ')),
                    warn: (...args) => AetherBridge.log('[warn] ' + args.map(a => String(a)).join(' ')),
                    error: (...args) => AetherBridge.error(args.map(a => String(a)).join(' '))
                };
                const process = {
                    version: 'v20.11.0-aether',
                    platform: 'android',
                    arch: ${JSONObject.quote(abi)},
                    cwd: () => ${JSONObject.quote(workingDir)},
                    env: { HOME: ${JSONObject.quote(context.filesDir.absolutePath + "/home")}, TERM: 'xterm-256color' }
                };
                const __fs = {
                    readFileSync: (p) => {
                        if (!AetherBridge.exists(String(p))) throw new Error('ENOENT: no such file ' + p);
                        return AetherBridge.readFile(String(p));
                    },
                    writeFileSync: (p, data) => AetherBridge.writeFile(String(p), String(data)),
                    existsSync: (p) => AetherBridge.exists(String(p)),
                    readdirSync: (p) => JSON.parse(AetherBridge.listDir(String(p || '.')))
                };
                const __path = {
                    join: (...parts) => parts.filter(Boolean).join('/').replace(/\/+/g, '/'),
                    basename: (p) => String(p).split('/').pop() || '',
                    dirname: (p) => { const s = String(p).split('/'); s.pop(); return s.join('/') || '.'; },
                    extname: (p) => { const b = String(p).split('/').pop() || ''; const i = b.lastIndexOf('.'); return i > 0 ? b.slice(i) : ''; }
                };
                const __os = {
                    platform: () => 'android',
                    arch: () => ${JSONObject.quote(abi)},
                    hostname: () => 'aether-node',
                    cpus: () => Array.from({ length: ${Runtime.getRuntime().availableProcessors()} }, () => ({ model: 'ARMv8' }))
                };
                const require = (mod) => {
                    if (mod === 'fs') return __fs;
                    if (mod === 'path') return __path;
                    if (mod === 'os') return __os;
                    if (mod === 'process') return process;
                    const candidates = [mod, mod + '.js', mod + '.json', 'node_modules/' + mod + '/index.js', 'node_modules/' + mod + '/package.json'];
                    for (const c of candidates) {
                        if (AetherBridge.exists(c)) {
                            const raw = AetherBridge.readFile(c);
                            if (c.endsWith('.json')) return JSON.parse(raw);
                            const module = { exports: {} };
                            const fn = new Function('exports', 'require', 'module', raw);
                            fn(module.exports, require, module);
                            return module.exports;
                        }
                    }
                    throw new Error("Cannot find module '" + mod + "'");
                };
                try {
                    const __res = eval(${JSONObject.quote(script)});
                    return JSON.stringify({ ok: true, value: __res === undefined ? null : (typeof __res === 'object' ? JSON.stringify(__res) : String(__res)) });
                } catch (e) {
                    return JSON.stringify({ ok: false, error: e.toString() });
                }
            })();
        """.trimIndent()

        try {
            suspendCancellableCoroutine { cont ->
                webView.evaluateJavascript(wrappedScript) { rawJson ->
                    val parsed = runCatching {
                        val unquoted = JSONObject("{\"v\":$rawJson}").optString("v", rawJson ?: "{}")
                        val obj = JSONObject(unquoted)
                        if (obj.optBoolean("ok", false)) {
                            val valStr = if (obj.isNull("value")) null else obj.optString("value")
                            JsExecutionResult(logs.toList(), valStr, null)
                        } else {
                            JsExecutionResult(logs.toList(), null, obj.optString("error", "Unknown JS error"))
                        }
                    }.getOrElse {
                        JsExecutionResult(logs.toList(), rawJson?.takeIf { it != "null" }, null)
                    }
                    if (cont.isActive) cont.resume(parsed)
                }
            }
        } finally {
            webView.destroy()
        }
    }

    private fun resolveSafe(cwd: File, path: String): File {
        val f = File(path)
        return if (f.isAbsolute) f else File(cwd, path)
    }
}
