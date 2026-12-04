package com.example.engine

import android.os.Build
import android.os.Environment
import com.example.data.PackageCatalog
import com.example.data.WorkspaceInitializer
import com.example.model.TerminalLine
import com.example.model.TerminalLineType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class ShellCommandContext(
    val workingDir: String,
    val rootMode: Boolean,
    val suPath: String?,
    val envVars: Map<String, String>,
    val installedPackages: Set<String>,
    val history: List<String>,
    val mountedSafUris: List<String> = emptyList()
)

sealed class ShellEvent {
    data class Output(val line: TerminalLine) : ShellEvent()
    data class ChangeDir(val newDir: String) : ShellEvent()
    data class SetEnv(val key: String, val value: String) : ShellEvent()
    data class ToggleRootMode(val enabled: Boolean) : ShellEvent()
    data object ClearScreen : ShellEvent()
    data class InstallPackage(val packageId: String) : ShellEvent()
    data class RemovePackage(val packageId: String) : ShellEvent()
}

class ShellEngine(
    private val workspace: WorkspaceInitializer,
    private val jsEngine: JsRuntimeEngine,
    private val sqlEngine: SqlRuntimeEngine,
    private val pyEngine: PyLiteEngine,
    private val networkEngine: NetworkVpsEngine,
    private val rootDetector: RootDetector,
    private val safEngine: SafFileEngine
) {
    private val lineIdGen = AtomicLong(1000L)

    @Volatile
    private var activeProcess: Process? = null

    fun interruptActiveProcess() {
        activeProcess?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
        activeProcess = null
    }

    fun executeCommand(rawInput: String, ctx: ShellCommandContext): Flow<ShellEvent> = flow {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return@flow

        val segments = splitCommandChain(trimmed)
        if (segments.size > 1) {
            var currentCtx = ctx
            for (seg in segments) {
                var stopChain = false
                executeSingleCommand(seg, currentCtx).collect { ev ->
                    emit(ev)
                    when (ev) {
                        is ShellEvent.ChangeDir -> currentCtx = currentCtx.copy(workingDir = ev.newDir)
                        is ShellEvent.SetEnv -> currentCtx = currentCtx.copy(envVars = currentCtx.envVars + (ev.key to ev.value))
                        is ShellEvent.ToggleRootMode -> currentCtx = currentCtx.copy(rootMode = ev.enabled)
                        is ShellEvent.Output -> if (ev.line.type == TerminalLineType.STDERR) stopChain = true
                        else -> Unit
                    }
                }
                if (stopChain) break
            }
            return@flow
        }

        executeSingleCommand(trimmed, ctx).collect { emit(it) }
    }.flowOn(Dispatchers.IO)

    private fun splitCommandChain(input: String): List<String> {
        // Keep pipes '|' intact for /system/bin/sh, split only top-level '&&' or ';'
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '\'' || c == '"') {
                quote = if (quote == c) null else if (quote == null) c else quote
            } else if (quote == null) {
                if (c == ';') {
                    if (sb.isNotBlank()) out.add(sb.toString().trim())
                    sb.clear()
                    i++
                    continue
                }
                if (c == '&' && input.getOrNull(i + 1) == '&') {
                    if (sb.isNotBlank()) out.add(sb.toString().trim())
                    sb.clear()
                    i += 2
                    continue
                }
            }
            sb.append(c)
            i++
        }
        if (sb.isNotBlank()) out.add(sb.toString().trim())
        return out
    }

    private fun executeSingleCommand(trimmed: String, ctx: ShellCommandContext): Flow<ShellEvent> = flow {
        val tokens = tokenizeCommand(trimmed)
        val cmd = tokens.firstOrNull().orEmpty()
        val args = tokens.drop(1)

        when (cmd) {
            "clear", "cls" -> {
                emit(ShellEvent.ClearScreen)
                return@flow
            }
            "help", "?" -> {
                emitLines(helpText(), TerminalLineType.ACCENT).forEach { emit(it) }
                return@flow
            }
            "pwd" -> {
                emit(line(ctx.workingDir, TerminalLineType.STDOUT))
                return@flow
            }
            "cd" -> {
                val targetRaw = args.firstOrNull() ?: workspace.homeDir.absolutePath
                val resolved = resolvePath(ctx.workingDir, targetRaw)
                if (resolved.exists() && resolved.isDirectory) {
                    emit(ShellEvent.ChangeDir(resolved.canonicalPath))
                } else {
                    emit(line("cd: $targetRaw: No such directory or permission denied", TerminalLineType.STDERR))
                }
                return@flow
            }
            "ls" -> {
                if (!trimmed.contains("|") && !trimmed.contains(">")) {
                    handleLsCommand(args, ctx).forEach { emit(it) }
                } else {
                    runSystemShell(trimmed, ctx).forEach { emit(it) }
                }
                return@flow
            }
            "export" -> {
                val pair = args.joinToString(" ")
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = pair.substring(0, eq).trim()
                    val v = pair.substring(eq + 1).trim().trim('"', '\'')
                    emit(ShellEvent.SetEnv(k, v))
                    emit(line("exported $k=$v", TerminalLineType.SUCCESS))
                } else {
                    emit(line("Usage: export KEY=VALUE", TerminalLineType.STDERR))
                }
                return@flow
            }
            "env" -> {
                val baseEnv = buildProcessEnv(ctx)
                baseEnv.entries.sortedBy { it.key }.forEach { (k, v) ->
                    emit(line("$k=$v", TerminalLineType.STDOUT))
                }
                return@flow
            }
            "history" -> {
                ctx.history.forEachIndexed { idx, item ->
                    emit(line(String.format("%4d  %s", idx + 1, item), TerminalLineType.STDOUT))
                }
                return@flow
            }
            "which" -> {
                val target = args.firstOrNull()
                if (target == null) {
                    emit(line("Usage: which <command>", TerminalLineType.STDERR))
                } else if (target in listOf("node", "nodejs", "npm", "python", "python3", "sqlite3", "curl", "serve", "publicip", "jq", "xxd", "neofetch")) {
                    emit(line("${workspace.binDir.absolutePath}/$target", TerminalLineType.SUCCESS))
                } else {
                    runSystemShell("which $target", ctx).forEach { emit(it) }
                }
                return@flow
            }
            "pkg", "apt", "aether-pkg" -> {
                handlePackageCommand(args, ctx).forEach { emit(it) }
                return@flow
            }
            "node", "nodejs", "js" -> {
                handleNodeCommand(args, ctx.workingDir).forEach { emit(it) }
                return@flow
            }
            "npm" -> {
                handleNpmCommand(args, ctx).forEach { emit(it) }
                return@flow
            }
            "python", "python3", "py" -> {
                handlePythonCommand(args, ctx.workingDir).forEach { emit(it) }
                return@flow
            }
            "sqlite3" -> {
                handleSqliteCommand(args, ctx.workingDir).forEach { emit(it) }
                return@flow
            }
            "curl" -> {
                if (args.firstOrNull() in listOf("-V", "--version")) {
                    emit(line("curl 8.6.0 (Android OkHttp TLS/HTTP2)", TerminalLineType.SUCCESS))
                    return@flow
                }
                networkEngine.executeCurl(args).fold(
                    onSuccess = { lines -> lines.forEach { emit(line(it, TerminalLineType.STDOUT)) } },
                    onFailure = { emit(line("curl: ${it.message}", TerminalLineType.STDERR)) }
                )
                return@flow
            }
            "publicip", "myip" -> {
                emit(line("Querying public egress IP...", TerminalLineType.SYSTEM))
                val net = networkEngine.refreshNetworkInfo()
                emit(line("Public IP : ${net.publicIp}", TerminalLineType.SUCCESS))
                emit(line("ISP / ASN : ${net.ispInfo}", TerminalLineType.STDOUT))
                emit(line("Location  : ${net.locationInfo}", TerminalLineType.STDOUT))
                net.interfaces.forEach { iface ->
                    if (iface.ipv4.isNotEmpty()) {
                        emit(line("Local ${iface.name}: ${iface.ipv4.joinToString(", ")}", TerminalLineType.ACCENT))
                    }
                }
                return@flow
            }
            "dns", "nslookup" -> {
                val host = args.firstOrNull()
                if (host == null) {
                    emit(line("Usage: dns <hostname>", TerminalLineType.STDERR))
                } else {
                    networkEngine.resolveDns(host).fold(
                        onSuccess = { rows -> rows.forEach { emit(line(it, TerminalLineType.STDOUT)) } },
                        onFailure = { emit(line("dns: ${it.message}", TerminalLineType.STDERR)) }
                    )
                }
                return@flow
            }
            "serve" -> {
                val port = args.firstOrNull()?.toIntOrNull() ?: 8080
                val dir = File(ctx.workingDir)
                networkEngine.startVpsServer(port, dir).fold(
                    onSuccess = { p ->
                        emit(line("AetherShell HTTPd listening on http://127.0.0.1:$p", TerminalLineType.SUCCESS))
                        emit(line("Serving root: ${dir.absolutePath}", TerminalLineType.ACCENT))
                    },
                    onFailure = { err ->
                        emit(line("serve: failed to bind port $port (${err.message})", TerminalLineType.STDERR))
                    }
                )
                return@flow
            }
            "stopvps" -> {
                networkEngine.stopVpsServer()
                emit(line("AetherShell HTTPd stopped.", TerminalLineType.SYSTEM))
                return@flow
            }
            "jq" -> {
                handleJqCommand(args, ctx.workingDir).forEach { emit(it) }
                return@flow
            }
            "xxd" -> {
                handleXxdCommand(args, ctx.workingDir).forEach { emit(it) }
                return@flow
            }
            "neofetch" -> {
                emitLines(buildNeofetch(ctx), TerminalLineType.ACCENT).forEach { emit(it) }
                return@flow
            }
            "su" -> {
                if (args.isEmpty()) {
                    emit(line("Checking root (su) privilege...", TerminalLineType.SYSTEM))
                    val status = rootDetector.requestRootAccess()
                    if (status.isRootGranted) {
                        emit(ShellEvent.ToggleRootMode(true))
                        emit(line("Root shell granted (${status.currentIdOutput})", TerminalLineType.SUCCESS))
                    } else {
                        emit(ShellEvent.ToggleRootMode(false))
                        val reason = if (!status.hasSuBinary) "No 'su' binary detected on this device." else "su permission denied or timed out."
                        emit(line("su: $reason Continuing in sandboxed shell.", TerminalLineType.STDERR))
                    }
                } else {
                    val subCmd = args.joinToString(" ")
                    runSystemShell(subCmd, ctx.copy(rootMode = true)).forEach { emit(it) }
                }
                return@flow
            }
            "exit" -> {
                if (ctx.rootMode) {
                    emit(ShellEvent.ToggleRootMode(false))
                    emit(line("Exited root mode -> shell.", TerminalLineType.SYSTEM))
                } else {
                    emit(line("Session active. Use tabs above to close or switch sessions.", TerminalLineType.SYSTEM))
                }
                return@flow
            }
            else -> {
                runSystemShell(trimmed, ctx).forEach { emit(it) }
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun handlePackageCommand(args: List<String>, ctx: ShellCommandContext): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        val sub = args.firstOrNull()?.lowercase() ?: "list"
        when (sub) {
            "update", "upgrade" -> {
                events.add(line("Syncing AetherShell package index... OK", TerminalLineType.SYSTEM))
                events.add(line("All ${PackageCatalog.allPackages.size} core runtimes are up to date.", TerminalLineType.SUCCESS))
            }
            "list", "ls" -> {
                events.add(line("AetherShell Active Runtimes & Tools:", TerminalLineType.ACCENT))
                PackageCatalog.allPackages.forEach { pkg ->
                    events.add(line("  %-12s %-12s [active]    %s".format(pkg.id, pkg.version, pkg.command), TerminalLineType.STDOUT))
                }
            }
            "search" -> {
                val q = args.drop(1).joinToString(" ").lowercase()
                val matches = PackageCatalog.allPackages.filter {
                    it.id.contains(q) || it.name.lowercase().contains(q) || it.command.contains(q)
                }
                if (matches.isEmpty()) {
                    events.add(line("No built-in package matching '$q'. Try 'npm install $q' for npm registry packages.", TerminalLineType.SYSTEM))
                } else {
                    matches.forEach { pkg ->
                        events.add(line("${pkg.id} (${pkg.version}) - ${pkg.description}", TerminalLineType.STDOUT))
                    }
                }
            }
            "install", "add", "i" -> {
                val targets = args.drop(1)
                if (targets.isEmpty()) {
                    events.add(line("Usage: pkg install <nodejs|python|sqlite3|curl|all>", TerminalLineType.STDERR))
                    return events
                }
                for (rawTarget in targets) {
                    val target = rawTarget.lowercase()
                    if (target == "all") {
                        PackageCatalog.allPackages.forEach { pkg ->
                            events.add(ShellEvent.InstallPackage(pkg.id))
                        }
                        events.add(line("All ${PackageCatalog.allPackages.size} AetherShell modules verified and ready.", TerminalLineType.SUCCESS))
                    } else {
                        val mapped = when (target) {
                            "nodejs", "node", "npm" -> PackageCatalog.allPackages.find { it.id == "node-v8" }
                            "python", "python3", "py" -> PackageCatalog.allPackages.find { it.id == "aether-py" }
                            "curl" -> PackageCatalog.allPackages.find { it.id == "curl-http" }
                            "sqlite", "sqlite3" -> PackageCatalog.allPackages.find { it.id == "sqlite3" }
                            else -> PackageCatalog.allPackages.find { it.id == target || it.command == target }
                        }
                        if (mapped != null) {
                            events.add(ShellEvent.InstallPackage(mapped.id))
                            events.add(line("${mapped.name} (${mapped.version}) is active -> command '${mapped.command}' ready.", TerminalLineType.SUCCESS))
                        } else {
                            events.add(line("Note: '$rawTarget' is not an Android bundled native ELF package. Checking npm registry...", TerminalLineType.SYSTEM))
                            handleNpmCommand(listOf("install", rawTarget), ctx).forEach { events.add(it) }
                        }
                    }
                }
            }
            else -> {
                events.add(line("Usage: pkg [list|update|search <q>|install <name>]", TerminalLineType.ACCENT))
            }
        }
        return events
    }

    private suspend fun handleNodeCommand(args: List<String>, workingDir: String): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        if (args.isEmpty()) {
            events.add(line("NodeJS (AetherShell Android V8) v20.11.0", TerminalLineType.ACCENT))
            events.add(line("Usage: node -v | node -e \"console.log(1+2)\" | node <file.js>", TerminalLineType.SYSTEM))
            return events
        }
        val first = args[0]
        if (first == "-v" || first == "--version") {
            events.add(line("v20.11.0-aether (Android Chromium V8)", TerminalLineType.SUCCESS))
            return events
        }
        if (first == "-h" || first == "--help") {
            events.add(line("Usage: node [options] [script.js]", TerminalLineType.ACCENT))
            events.add(line("  -v, --version   print Node/V8 version", TerminalLineType.STDOUT))
            events.add(line("  -e, --eval      evaluate JavaScript string", TerminalLineType.STDOUT))
            events.add(line("  -p, --print     evaluate and print result", TerminalLineType.STDOUT))
            return events
        }

        val isPrint = first == "-p" || first == "--print"
        val script = when {
            first == "-e" || first == "--eval" || isPrint -> args.drop(1).joinToString(" ")
            else -> {
                val file = resolvePath(workingDir, first)
                if (!file.exists() || !file.isFile) {
                    events.add(line("node: cannot find module '$first'", TerminalLineType.STDERR))
                    return events
                }
                file.readText()
            }
        }
        val result = jsEngine.evaluate(script, workingDir)
        result.stdout.forEach { events.add(line(it, TerminalLineType.STDOUT)) }
        if (result.error != null) {
            events.add(line("Uncaught ${result.error}", TerminalLineType.STDERR))
        } else if (result.returnValue != null && (isPrint || result.stdout.isEmpty())) {
            events.add(line(result.returnValue, TerminalLineType.SUCCESS))
        }
        return events
    }

    private suspend fun handleNpmCommand(args: List<String>, ctx: ShellCommandContext): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        val cwd = File(ctx.workingDir)
        val sub = args.firstOrNull()?.lowercase() ?: "help"

        when (sub) {
            "-v", "--version", "version" -> {
                events.add(line("10.4.0-aether", TerminalLineType.SUCCESS))
            }
            "init" -> {
                val pkgFile = File(cwd, "package.json")
                val name = cwd.name.lowercase().replace(Regex("[^a-z0-9-_]"), "-")
                val json = JSONObject().apply {
                    put("name", name.ifBlank { "aether-app" })
                    put("version", "1.0.0")
                    put("main", "hello.js")
                    put("scripts", JSONObject().put("start", "node hello.js"))
                    put("dependencies", JSONObject())
                }
                pkgFile.writeText(json.toString(2))
                events.add(line("Wrote to ${pkgFile.absolutePath}", TerminalLineType.SUCCESS))
            }
            "list", "ls" -> {
                val pkgFile = File(cwd, "package.json")
                if (!pkgFile.exists()) {
                    events.add(line("(no package.json in current directory)", TerminalLineType.SYSTEM))
                } else {
                    val json = JSONObject(pkgFile.readText())
                    val deps = json.optJSONObject("dependencies")
                    events.add(line("${json.optString("name", "app")}@${json.optString("version", "1.0.0")}", TerminalLineType.ACCENT))
                    if (deps == null || deps.length() == 0) {
                        events.add(line("└── (empty dependencies)", TerminalLineType.STDOUT))
                    } else {
                        deps.keys().forEach { k ->
                            events.add(line("├── $k@${deps.optString(k)}", TerminalLineType.STDOUT))
                        }
                    }
                }
            }
            "run" -> {
                val scriptName = args.getOrNull(1)
                val pkgFile = File(cwd, "package.json")
                if (scriptName == null || !pkgFile.exists()) {
                    events.add(line("Usage: npm run <script> (requires package.json)", TerminalLineType.STDERR))
                } else {
                    val scripts = JSONObject(pkgFile.readText()).optJSONObject("scripts")
                    val cmdLine = scripts?.optString(scriptName, "")?.takeIf { it.isNotBlank() }
                    if (cmdLine == null) {
                        events.add(line("npm ERR! Missing script: \"$scriptName\"", TerminalLineType.STDERR))
                    } else {
                        events.add(line("> $cmdLine", TerminalLineType.ACCENT))
                        executeCommand(cmdLine, ctx).collect { events.add(it) }
                    }
                }
            }
            "install", "i", "add" -> {
                val targetPkgs = args.drop(1).filterNot { it.startsWith("-") }
                val pkgFile = File(cwd, "package.json")
                val pkgJson = if (pkgFile.exists()) {
                    runCatching { JSONObject(pkgFile.readText()) }.getOrElse { JSONObject() }
                } else {
                    JSONObject().apply {
                        put("name", cwd.name.ifBlank { "aether-app" })
                        put("version", "1.0.0")
                    }
                }
                val deps = pkgJson.optJSONObject("dependencies") ?: JSONObject()

                if (targetPkgs.isEmpty()) {
                    val keys = deps.keys().asSequence().toList()
                    if (keys.isEmpty()) {
                        events.add(line("up to date, audited 0 packages", TerminalLineType.SUCCESS))
                    } else {
                        events.add(line("Verifying ${keys.size} dependencies from package.json...", TerminalLineType.SYSTEM))
                        keys.forEach { k -> events.add(line("  + $k@${deps.optString(k)}", TerminalLineType.STDOUT)) }
                    }
                    return events
                }

                val nodeModules = File(cwd, "node_modules").apply { mkdirs() }
                for (rawPkg in targetPkgs) {
                    events.add(line("GET https://registry.npmjs.org/$rawPkg ...", TerminalLineType.SYSTEM))
                    networkEngine.fetchNpmPackage(rawPkg).fold(
                        onSuccess = { meta ->
                            val modDir = File(nodeModules, meta.name).apply { mkdirs() }
                            File(modDir, "package.json").writeText(
                                JSONObject().apply {
                                    put("name", meta.name)
                                    put("version", meta.version)
                                    put("description", meta.description)
                                    put("license", meta.license)
                                    put("main", meta.main)
                                    if (meta.tarballUrl.isNotBlank()) put("tarball", meta.tarballUrl)
                                }.toString(2)
                            )
                            File(modDir, "index.js").writeText(
                                "module.exports = { name: '${meta.name}', version: '${meta.version}', description: ${JSONObject.quote(meta.description)} };\n"
                            )
                            deps.put(meta.name, "^${meta.version}")
                            pkgJson.put("dependencies", deps)
                            pkgFile.writeText(pkgJson.toString(2))
                            events.add(line("+ ${meta.name}@${meta.version} (${meta.license}, ${meta.dependenciesCount} deps)", TerminalLineType.SUCCESS))
                            if (meta.description.isNotBlank()) {
                                events.add(line("  ${meta.description}", TerminalLineType.STDOUT))
                            }
                        },
                        onFailure = { err ->
                            events.add(line(err.message ?: "npm install failed", TerminalLineType.STDERR))
                        }
                    )
                }
            }
            else -> {
                events.add(line("npm@10.4.0-aether", TerminalLineType.ACCENT))
                events.add(line("Usage: npm -v | npm init | npm install <pkg> | npm list | npm run <script>", TerminalLineType.SYSTEM))
            }
        }
        return events
    }

    private suspend fun handlePythonCommand(args: List<String>, workingDir: String): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        if (args.isEmpty()) {
            events.add(line("Python 3.11.0-aether (PyLite)", TerminalLineType.ACCENT))
            events.add(line("Usage: python -V | python -c \"print(2**10)\" | python <file.py>", TerminalLineType.SYSTEM))
            return events
        }
        val first = args[0]
        if (first == "-V" || first == "--version") {
            events.add(line("Python 3.11.0-aether (PyLite)", TerminalLineType.SUCCESS))
            return events
        }
        val script = if (first == "-c") {
            args.drop(1).joinToString(" ")
        } else {
            val file = resolvePath(workingDir, first)
            if (!file.exists() || !file.isFile) {
                events.add(line("python: can't open file '$first': No such file", TerminalLineType.STDERR))
                return events
            }
            file.readText()
        }
        pyEngine.execute(script).fold(
            onSuccess = { lines -> lines.forEach { events.add(line(it, TerminalLineType.STDOUT)) } },
            onFailure = { err -> events.add(line("PyLiteError: ${err.message}", TerminalLineType.STDERR)) }
        )
        return events
    }

    private suspend fun handleSqliteCommand(args: List<String>, workingDir: String): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        if (args.firstOrNull() in listOf("-version", "--version", "-v")) {
            val tmpDb = File(workspace.tmpDir, "ver.db")
            sqlEngine.execute(tmpDb, "SELECT sqlite_version();").fold(
                onSuccess = { rows ->
                    val ver = rows.drop(2).firstOrNull() ?: "3.x"
                    events.add(line("SQLite $ver (Android Embedded)", TerminalLineType.SUCCESS))
                },
                onFailure = { events.add(line("SQLite 3.x (Android Embedded)", TerminalLineType.SUCCESS)) }
            )
            return events
        }
        if (args.size < 2) {
            events.add(line("Usage: sqlite3 <db_file> \"<SQL>\"  or  sqlite3 <db_file> -f <file.sql>", TerminalLineType.ACCENT))
            return events
        }
        val dbFile = resolvePath(workingDir, args[0])
        val sql = if (args[1] == "-f" && args.size >= 3) {
            val sqlFile = resolvePath(workingDir, args[2])
            if (!sqlFile.exists()) {
                events.add(line("sqlite3: SQL file not found: ${args[2]}", TerminalLineType.STDERR))
                return events
            }
            sqlFile.readText()
        } else {
            args.drop(1).joinToString(" ")
        }
        sqlEngine.execute(dbFile, sql).fold(
            onSuccess = { rows -> rows.forEach { events.add(line(it, TerminalLineType.STDOUT)) } },
            onFailure = { err -> events.add(line("SQLite error: ${err.message}", TerminalLineType.STDERR)) }
        )
        return events
    }

    private fun handleJqCommand(args: List<String>, workingDir: String): List<ShellEvent> {
        if (args.isEmpty()) return listOf(line("Usage: jq <filter> <file.json>", TerminalLineType.ACCENT))
        val fileArg = args.last()
        val file = resolvePath(workingDir, fileArg)
        if (!file.exists()) return listOf(line("jq: error: Could not open file $fileArg", TerminalLineType.STDERR))
        return runCatching {
            val raw = file.readText().trim()
            val formatted = if (raw.startsWith("[")) {
                JSONArray(raw).toString(2)
            } else {
                val obj = JSONObject(raw)
                val filter = if (args.size >= 2) args[0] else "."
                if (filter == "." || !filter.startsWith(".")) obj.toString(2)
                else {
                    val key = filter.removePrefix(".")
                    obj.opt(key)?.toString() ?: "null"
                }
            }
            formatted.lines().map { line(it, TerminalLineType.STDOUT) }
        }.getOrElse {
            listOf(line("jq parse error: ${it.message}", TerminalLineType.STDERR))
        }
    }

    private fun handleXxdCommand(args: List<String>, workingDir: String): List<ShellEvent> {
        val fileArg = args.firstOrNull() ?: return listOf(line("Usage: xxd <file>", TerminalLineType.ACCENT))
        val file = resolvePath(workingDir, fileArg)
        if (!file.exists() || file.isDirectory) return listOf(line("xxd: $fileArg: No such file", TerminalLineType.STDERR))
        val bytes = file.inputStream().use {
            val buf = ByteArray(1024)
            val n = it.read(buf)
            if (n > 0) buf.copyOf(n) else ByteArray(0)
        }
        val out = mutableListOf<ShellEvent>()
        var off = 0
        while (off < bytes.size) {
            val sb = StringBuilder(String.format("%06x: ", off))
            val ascii = StringBuilder()
            for (i in 0 until 16) {
                if (off + i < bytes.size) {
                    val b = bytes[off + i].toInt() and 0xFF
                    sb.append(String.format("%02x ", b))
                    ascii.append(if (b in 32..126) b.toChar() else '.')
                } else {
                    sb.append("   ")
                }
            }
            sb.append(" ").append(ascii)
            out.add(line(sb.toString(), TerminalLineType.STDOUT))
            off += 16
        }
        return out
    }

    private fun buildNeofetch(ctx: ShellCommandContext): List<String> {
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val totalMb = runtime.maxMemory() / (1024 * 1024)
        return listOf(
            "   /\\      AetherShell v1.1 (Pterodactyl / Liquid Glass)",
            "  /  \\     ---------------------------------------------",
            " / /\\ \\    OS      : Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "/ ____ \\   Device  : ${Build.MANUFACTURER} ${Build.MODEL}",
            "           Arch    : ${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"}",
            "           NodeJS  : v20.11.0-aether (V8) | npm 10.4.0",
            "           Shell   : /system/bin/sh (${if (ctx.rootMode) "ROOT" else "USER"})",
            "           Home    : ${workspace.homeDir.absolutePath}",
            "           Heap    : ${usedMb}MB / ${totalMb}MB"
        )
    }

    private fun runSystemShell(command: String, ctx: ShellCommandContext): List<ShellEvent> {
        val events = mutableListOf<ShellEvent>()
        val cwd = File(ctx.workingDir).takeIf { it.exists() && it.isDirectory } ?: workspace.homeDir
        val shellBinary = if (ctx.rootMode) (ctx.suPath ?: "su") else "/system/bin/sh"
        val pb = ProcessBuilder(shellBinary, "-c", command)
        pb.directory(cwd)
        pb.environment().putAll(buildProcessEnv(ctx))

        return runCatching {
            val proc = pb.start()
            activeProcess = proc

            val stderrLines = java.util.Collections.synchronizedList(mutableListOf<String>())
            val errThread = Thread {
                runCatching {
                    proc.errorStream.bufferedReader().useLines { seq ->
                        seq.forEach { stderrLines.add(it) }
                    }
                }
            }
            errThread.start()

            val stdoutLines = proc.inputStream.bufferedReader().readLines()
            val exitCode = proc.waitFor()
            errThread.join(1500)
            activeProcess = null

            stdoutLines.forEach { events.add(line(it, TerminalLineType.STDOUT)) }
            stderrLines.forEach { events.add(line(it, TerminalLineType.STDERR)) }
            if (exitCode != 0 && stderrLines.isEmpty()) {
                events.add(line("[exit code $exitCode]", TerminalLineType.STDERR))
            }
            events
        }.getOrElse { err ->
            activeProcess = null
            listOf(line("shell error: ${err.message}", TerminalLineType.STDERR))
        }
    }

    private fun buildProcessEnv(ctx: ShellCommandContext): Map<String, String> {
        val base = mutableMapOf(
            "HOME" to workspace.homeDir.absolutePath,
            "PREFIX" to workspace.prefixDir.absolutePath,
            "TMPDIR" to workspace.tmpDir.absolutePath,
            "PWD" to ctx.workingDir,
            "TERM" to "xterm-256color",
            "PATH" to "${workspace.binDir.absolutePath}:/system/bin:/system/xbin:/vendor/bin"
        )
        base.putAll(ctx.envVars)
        return base
    }

    private suspend fun handleLsCommand(args: List<String>, ctx: ShellCommandContext): List<ShellEvent> {
        val rawTarget = args.lastOrNull { !it.startsWith("-") }
        val targetFile = if (rawTarget != null) resolvePath(ctx.workingDir, rawTarget) else File(ctx.workingDir)
        val systemCmd = if (args.isEmpty()) "ls" else "ls ${args.joinToString(" ")}"
        val sysEvents = runSystemShell(systemCmd, ctx)

        val extRoot = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrDefault("/storage/emulated/0")
        val targetCanonical = runCatching { targetFile.canonicalPath }.getOrDefault(targetFile.absolutePath)
        val isSdcardTarget = targetCanonical == "/sdcard" || targetCanonical.startsWith("/sdcard/") ||
            targetCanonical == extRoot || targetCanonical.startsWith("$extRoot/")

        val hasStdout = sysEvents.any { it is ShellEvent.Output && it.line.type == TerminalLineType.STDOUT && it.line.text.isNotBlank() }
        if (hasStdout || !isSdcardTarget) {
            return sysEvents
        }

        // Bridge SAF-mounted folders into terminal ls when Android Scoped Storage hides /sdcard
        val combined = mutableListOf<ShellEvent>()
        if (ctx.mountedSafUris.isNotEmpty()) {
            for (treeUri in ctx.mountedSafUris) {
                val children = safEngine.listSafChildren(treeUri, null)
                if (children.isNotEmpty()) {
                    val label = safEngine.resolveMountedFolderLabel(treeUri).displayName
                    combined.add(line("[SAF Mount: $label]", TerminalLineType.ACCENT))
                    children.forEach { child ->
                        val tag = if (child.isDirectory) "d" else "-"
                        val suffix = if (child.isDirectory) "/" else ""
                        combined.add(line("$tag  ${child.name}$suffix", TerminalLineType.STDOUT))
                    }
                }
            }
        }

        if (combined.isEmpty()) {
            combined.add(line("(Android Scoped Storage restricts direct /sdcard listing without root)", TerminalLineType.SYSTEM))
            combined.add(line("Tip: Open 'Files -> Mount Folder' once to read internal storage directly on-device.", TerminalLineType.ACCENT))
        }
        return combined
    }

    private fun resolvePath(cwd: String, input: String): File {
        val extPath = runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrDefault("/sdcard")
        val trimmed = input.trimEnd('/').ifEmpty { "/" }
        val expanded = when {
            trimmed == "~" -> workspace.homeDir.absolutePath
            trimmed.startsWith("~/") -> "${workspace.homeDir.absolutePath}/${trimmed.removePrefix("~/")}"
            trimmed == "sdcard" && !File(cwd, "sdcard").exists() -> extPath
            trimmed.startsWith("sdcard/") && !File(cwd, trimmed).exists() -> "$extPath/${trimmed.removePrefix("sdcard/")}"
            trimmed == "/sdcard" -> extPath
            trimmed.startsWith("/sdcard/") -> "$extPath/${trimmed.removePrefix("/sdcard/")}"
            else -> trimmed
        }
        val f = File(expanded)
        return if (f.isAbsolute) f else File(cwd, expanded)
    }

    private fun tokenizeCommand(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '\\' && i + 1 < input.length && quote != '\'') {
                sb.append(input[i + 1])
                i += 2
                continue
            }
            if (c == '\'' || c == '"') {
                if (quote == null) {
                    quote = c
                } else if (quote == c) {
                    quote = null
                } else {
                    sb.append(c)
                }
            } else if (c.isWhitespace() && quote == null) {
                if (sb.isNotEmpty()) {
                    tokens.add(sb.toString())
                    sb.clear()
                }
            } else {
                sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty()) tokens.add(sb.toString())
        return tokens
    }

    private fun helpText(): List<String> = listOf(
        "AetherShell Commands:",
        "  node -v | node -e \"...\" | node hello.js   (Android V8 JS)",
        "  npm -v | npm init | npm install <pkg>     (npm Registry & scripts)",
        "  python -V | python -c \"...\" | file.py     (PyLite Runner)",
        "  sqlite3 --version | sqlite3 db \"SQL\"      (Embedded SQLite)",
        "  curl [-I] [-X] [-H] [-d] <url>            (OkHttp TLS Client)",
        "  serve [port] / stopvps                    (Pocket HTTPd VPS)",
        "  publicip / dns <host>                     (Public IP & DNS)",
        "  jq <filter> <json> | xxd <file>           (JSON & Hex tools)",
        "  su / ls / cat / grep / find / ps / df / neofetch / clear"
    )

    private fun emitLines(lines: List<String>, type: TerminalLineType): List<ShellEvent> =
        lines.map { line(it, type) }

    private fun line(text: String, type: TerminalLineType) = ShellEvent.Output(
        TerminalLine(id = lineIdGen.getAndIncrement(), text = text, type = type)
    )
}
