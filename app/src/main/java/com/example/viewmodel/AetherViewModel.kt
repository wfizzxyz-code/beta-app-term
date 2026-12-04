package com.example.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PackageCatalog
import com.example.data.PreferencesRepository
import com.example.data.WorkspaceInitializer
import com.example.engine.JsRuntimeEngine
import com.example.engine.NetworkVpsEngine
import com.example.engine.PyLiteEngine
import com.example.engine.RootDetector
import com.example.engine.SafFileEngine
import com.example.engine.ShellCommandContext
import com.example.engine.ShellEngine
import com.example.engine.ShellEvent
import com.example.engine.SqlRuntimeEngine
import com.example.model.BackdropStyle
import com.example.model.FileNode
import com.example.model.FileSourceType
import com.example.model.GlassThemeConfig
import com.example.model.MountedFolder
import com.example.model.NetworkStatus
import com.example.model.RootStatus
import com.example.model.SystemTelemetry
import com.example.model.TerminalLine
import com.example.model.TerminalLineType
import com.example.model.TerminalSession
import com.example.model.UserProfileConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class AetherTab {
    TERMINAL,
    FILES,
    NETWORK,
    PROFILE,
    THEME
}

data class FileInspectorState(
    val node: FileNode,
    val textContent: String,
    val hexContent: String,
    val isBinary: Boolean,
    val isEditing: Boolean = false,
    val statusMessage: String? = null
)

data class FilesBrowserState(
    val sourceMode: FileSourceType = FileSourceType.WORKSPACE,
    val currentLocalDir: String = "",
    val currentSafTreeUri: String? = null,
    val safStack: List<Pair<String, String>> = emptyList(),
    val nodes: List<FileNode> = emptyList(),
    val mountedFolders: List<MountedFolder> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val inspector: FileInspectorState? = null
)

class AetherViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    val workspace = WorkspaceInitializer(application).apply { ensureInitialized() }
    private val rootDetector = RootDetector()
    private val jsEngine = JsRuntimeEngine(application)
    private val sqlEngine = SqlRuntimeEngine()
    private val pyEngine = PyLiteEngine()
    val networkEngine = NetworkVpsEngine()
    val safEngine = SafFileEngine(application)
    private val telemetryCollector = com.example.engine.HardwareTelemetryCollector(application)
    private val shellEngine = ShellEngine(
        workspace = workspace,
        jsEngine = jsEngine,
        sqlEngine = sqlEngine,
        pyEngine = pyEngine,
        networkEngine = networkEngine,
        rootDetector = rootDetector,
        safEngine = safEngine
    )

    private val lineIdGen = AtomicLong(1L)
    private var activeCommandJob: Job? = null

    val themeConfig: StateFlow<GlassThemeConfig> = prefsRepo.themeConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GlassThemeConfig())

    val userProfile: StateFlow<UserProfileConfig> = prefsRepo.userProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfileConfig())

    val installedPackageIds: StateFlow<Set<String>> = prefsRepo.installedPackagesFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            PackageCatalog.allPackages.map { it.id }.toSet()
        )

    val networkStatus: StateFlow<NetworkStatus> = networkEngine.status

    private val _selectedTab = MutableStateFlow(AetherTab.TERMINAL)
    val selectedTab: StateFlow<AetherTab> = _selectedTab.asStateFlow()

    private val _rootStatus = MutableStateFlow(RootStatus())
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    private val _telemetry = MutableStateFlow(SystemTelemetry())
    val telemetry: StateFlow<SystemTelemetry> = _telemetry.asStateFlow()

    private val _sessions = MutableStateFlow(listOf(createInitialSession(1)))
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow(_sessions.value.first().id)
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _filesState = MutableStateFlow(
        FilesBrowserState(currentLocalDir = workspace.homeDir.absolutePath)
    )
    val filesState: StateFlow<FilesBrowserState> = _filesState.asStateFlow()

    init {
        viewModelScope.launch {
            _rootStatus.value = rootDetector.inspectStatus()
        }
        viewModelScope.launch {
            networkEngine.refreshNetworkInfo()
        }
        viewModelScope.launch {
            refreshTelemetry()
        }
        viewModelScope.launch {
            prefsRepo.mountedSafUrisFlow.collect { uris ->
                val folders = uris.map { safEngine.resolveMountedFolderLabel(it) }
                _filesState.update { it.copy(mountedFolders = folders) }
            }
        }
        refreshFiles()
    }

    private fun createInitialSession(index: Int): TerminalSession {
        val banner = listOf(
            TerminalLine(
                id = lineIdGen.getAndIncrement(),
                text = "AetherShell v1.1 • Pterodactyl Liquid-Glass Node",
                type = TerminalLineType.ACCENT
            ),
            TerminalLine(
                id = lineIdGen.getAndIncrement(),
                text = "Android ${Build.VERSION.RELEASE} (${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"}) | Node V8 v20.11 | npm 10.4",
                type = TerminalLineType.SYSTEM
            ),
            TerminalLine(
                id = lineIdGen.getAndIncrement(),
                text = "Try 'node -v', 'npm -v', 'npm install lodash', 'publicip', or 'help'.",
                type = TerminalLineType.SYSTEM
            )
        )
        return TerminalSession(
            id = UUID.randomUUID().toString(),
            title = "tty$index",
            workingDir = workspace.homeDir.absolutePath,
            lines = banner
        )
    }

    fun selectTab(tab: AetherTab) {
        _selectedTab.value = tab
        if (tab == AetherTab.PROFILE || tab == AetherTab.TERMINAL) {
            refreshTelemetry()
        }
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            _telemetry.value = telemetryCollector.collect()
        }
    }

    fun saveUserProfile(profile: UserProfileConfig) {
        viewModelScope.launch {
            prefsRepo.saveUserProfile(profile)
        }
    }

    fun setCustomWallpaper(uri: Uri?) {
        uri ?: return
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val outFile = File(getApplication<Application>().filesDir, "custom_wallpaper.jpg")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    outFile.absolutePath
                }.getOrNull()
            } ?: return@launch

            val next = themeConfig.value.copy(
                backdropStyle = BackdropStyle.CUSTOM_WALLPAPER,
                customWallpaperPath = savedPath,
                wallpaperRevision = System.currentTimeMillis()
            )
            prefsRepo.saveThemeConfig(next)
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(getApplication<Application>().filesDir, "custom_wallpaper.jpg").delete()
            }
            val next = themeConfig.value.copy(
                backdropStyle = BackdropStyle.AETHER_ART,
                customWallpaperPath = null,
                wallpaperRevision = System.currentTimeMillis()
            )
            prefsRepo.saveThemeConfig(next)
        }
    }

    fun createNewSession() {
        val nextIdx = _sessions.value.size + 1
        val s = createInitialSession(nextIdx)
        _sessions.update { it + s }
        _activeSessionId.value = s.id
    }

    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
    }

    fun closeSession(sessionId: String) {
        val current = _sessions.value
        if (current.size <= 1) return
        val remaining = current.filterNot { it.id == sessionId }
        _sessions.value = remaining
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = remaining.last().id
        }
    }

    fun runCommand(rawInput: String, switchToTerminal: Boolean = false) {
        val cmd = rawInput.trim()
        if (cmd.isEmpty()) return
        if (switchToTerminal) {
            _selectedTab.value = AetherTab.TERMINAL
        }
        val session = _sessions.value.find { it.id == _activeSessionId.value } ?: return

        val promptPrefix = if (session.rootMode) "#" else "$"
        val shortDir = session.workingDir.replace(workspace.homeDir.absolutePath, "~")
        appendLines(
            session.id,
            listOf(
                TerminalLine(
                    id = lineIdGen.getAndIncrement(),
                    text = "$shortDir $promptPrefix $cmd",
                    type = TerminalLineType.COMMAND
                )
            ),
            addToHistory = cmd,
            setRunning = true
        )

        val ctx = ShellCommandContext(
            workingDir = session.workingDir,
            rootMode = session.rootMode,
            suPath = _rootStatus.value.suPath,
            envVars = session.envVars,
            installedPackages = installedPackageIds.value,
            history = session.history + cmd,
            mountedSafUris = _filesState.value.mountedFolders.map { it.uriString }
        )

        activeCommandJob?.cancel()
        activeCommandJob = viewModelScope.launch {
            try {
                shellEngine.executeCommand(cmd, ctx).collect { event ->
                    when (event) {
                        is ShellEvent.Output -> appendLines(session.id, listOf(event.line))
                        is ShellEvent.ChangeDir -> updateSession(session.id) {
                            it.copy(workingDir = event.newDir)
                        }
                        is ShellEvent.SetEnv -> updateSession(session.id) {
                            it.copy(envVars = it.envVars + (event.key to event.value))
                        }
                        is ShellEvent.ToggleRootMode -> {
                            updateSession(session.id) { it.copy(rootMode = event.enabled) }
                            _rootStatus.value = rootDetector.inspectStatus().copy(isRootGranted = event.enabled)
                        }
                        ShellEvent.ClearScreen -> updateSession(session.id) {
                            it.copy(lines = emptyList())
                        }
                        is ShellEvent.InstallPackage -> prefsRepo.setPackageInstalled(event.packageId, true)
                        is ShellEvent.RemovePackage -> prefsRepo.setPackageInstalled(event.packageId, false)
                    }
                }
            } finally {
                updateSession(session.id) { it.copy(isRunning = false) }
                refreshFiles()
            }
        }
    }

    fun interruptCommand() {
        shellEngine.interruptActiveProcess()
        activeCommandJob?.cancel()
        val sid = _activeSessionId.value
        appendLines(
            sid,
            listOf(
                TerminalLine(
                    id = lineIdGen.getAndIncrement(),
                    text = "^C (Interrupted)",
                    type = TerminalLineType.STDERR
                )
            )
        )
        updateSession(sid) { it.copy(isRunning = false) }
    }

    fun toggleRootMode() {
        val sid = _activeSessionId.value
        val session = _sessions.value.find { it.id == sid } ?: return
        if (session.rootMode) {
            updateSession(sid) { it.copy(rootMode = false) }
            appendLines(
                sid,
                listOf(
                    TerminalLine(
                        id = lineIdGen.getAndIncrement(),
                        text = "Switched back to standard shell.",
                        type = TerminalLineType.SYSTEM
                    )
                )
            )
        } else {
            runCommand("su")
        }
    }

    fun updateThemeConfig(transform: (GlassThemeConfig) -> GlassThemeConfig) {
        viewModelScope.launch {
            val next = transform(themeConfig.value)
            prefsRepo.saveThemeConfig(next)
        }
    }

    fun refreshNetwork() {
        viewModelScope.launch {
            networkEngine.refreshNetworkInfo()
        }
    }

    fun toggleVpsServer(port: Int) {
        val current = networkStatus.value
        if (current.vpsRunning) {
            networkEngine.stopVpsServer()
        } else {
            val sid = _activeSessionId.value
            val dir = _sessions.value.find { it.id == sid }?.workingDir?.let { File(it) } ?: workspace.homeDir
            networkEngine.startVpsServer(port, dir)
        }
    }

    // --- File Explorer & SAF ---

    fun setFileSourceMode(mode: FileSourceType) {
        when (mode) {
            FileSourceType.WORKSPACE -> {
                _filesState.update {
                    it.copy(
                        sourceMode = FileSourceType.WORKSPACE,
                        currentLocalDir = workspace.homeDir.absolutePath,
                        currentSafTreeUri = null,
                        safStack = emptyList(),
                        inspector = null
                    )
                }
                refreshFiles()
            }
            FileSourceType.ANDROID_FS -> {
                val sdcard = File("/sdcard")
                val startDir = if (sdcard.exists() && sdcard.canRead()) "/sdcard" else "/"
                _filesState.update {
                    it.copy(
                        sourceMode = FileSourceType.ANDROID_FS,
                        currentLocalDir = startDir,
                        currentSafTreeUri = null,
                        safStack = emptyList(),
                        inspector = null
                    )
                }
                refreshFiles()
            }
            FileSourceType.SAF_MOUNT -> {
                val firstMount = _filesState.value.mountedFolders.firstOrNull()
                _filesState.update {
                    it.copy(
                        sourceMode = FileSourceType.SAF_MOUNT,
                        currentSafTreeUri = firstMount?.uriString,
                        safStack = emptyList(),
                        inspector = null
                    )
                }
                refreshFiles()
            }
        }
    }

    fun onSafFolderPicked(uri: Uri?) {
        uri ?: return
        val mounted = safEngine.persistTreePermission(uri) ?: return
        viewModelScope.launch {
            prefsRepo.addMountedSafUri(mounted.uriString)
            _filesState.update {
                it.copy(
                    sourceMode = FileSourceType.SAF_MOUNT,
                    currentSafTreeUri = mounted.uriString,
                    safStack = emptyList(),
                    inspector = null
                )
            }
            refreshFiles()
        }
    }

    fun selectMountedFolder(folder: MountedFolder) {
        _filesState.update {
            it.copy(
                sourceMode = FileSourceType.SAF_MOUNT,
                currentSafTreeUri = folder.uriString,
                safStack = emptyList(),
                inspector = null
            )
        }
        refreshFiles()
    }

    fun onSingleFilePicked(uri: Uri?) {
        uri ?: return
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "picked_file"
        val node = FileNode(
            name = name,
            path = uri.toString(),
            uriString = uri.toString(),
            isDirectory = false,
            sizeBytes = 0L,
            lastModified = System.currentTimeMillis(),
            sourceType = FileSourceType.SAF_MOUNT
        )
        openFileInspector(node)
    }

    fun refreshFiles() {
        val st = _filesState.value
        viewModelScope.launch {
            _filesState.update { it.copy(isLoading = true, error = null) }
            when (st.sourceMode) {
                FileSourceType.WORKSPACE, FileSourceType.ANDROID_FS -> {
                    val dir = File(st.currentLocalDir.ifBlank { workspace.homeDir.absolutePath })
                    val nodes = safEngine.listLocalDirectory(dir, st.sourceMode)
                    _filesState.update { it.copy(nodes = nodes, isLoading = false) }
                }
                FileSourceType.SAF_MOUNT -> {
                    val tree = st.currentSafTreeUri
                    if (tree == null) {
                        _filesState.update { it.copy(nodes = emptyList(), isLoading = false) }
                    } else {
                        val parentDocId = st.safStack.lastOrNull()?.first
                        val nodes = safEngine.listSafChildren(tree, parentDocId)
                        _filesState.update { it.copy(nodes = nodes, isLoading = false) }
                    }
                }
            }
        }
    }

    fun navigateInto(node: FileNode) {
        if (!node.isDirectory) {
            openFileInspector(node)
            return
        }
        val st = _filesState.value
        if (st.sourceMode == FileSourceType.SAF_MOUNT) {
            _filesState.update { it.copy(safStack = it.safStack + (node.path to node.name)) }
        } else {
            _filesState.update { it.copy(currentLocalDir = node.path) }
        }
        refreshFiles()
    }

    fun navigateUpDirectory() {
        val st = _filesState.value
        if (st.sourceMode == FileSourceType.SAF_MOUNT) {
            if (st.safStack.isNotEmpty()) {
                _filesState.update { it.copy(safStack = it.safStack.dropLast(1)) }
                refreshFiles()
            }
        } else {
            val current = File(st.currentLocalDir)
            val parent = current.parentFile
            if (parent != null && parent.canRead()) {
                _filesState.update { it.copy(currentLocalDir = parent.absolutePath) }
                refreshFiles()
            }
        }
    }

    fun jumpLocalPath(path: String) {
        _filesState.update {
            it.copy(
                sourceMode = FileSourceType.ANDROID_FS,
                currentLocalDir = path,
                inspector = null
            )
        }
        refreshFiles()
    }

    fun openFileInspector(node: FileNode) {
        viewModelScope.launch {
            safEngine.readFileBytes(node).fold(
                onSuccess = { bytes ->
                    val nonPrintable = bytes.take(512).count { b ->
                        val v = b.toInt() and 0xFF
                        v < 9 || (v in 14..31)
                    }
                    val isBin = nonPrintable > 12
                    val text = if (isBin) "(Binary file - switch to Hex tab to inspect bytes)" else String(bytes, Charsets.UTF_8)
                    val hex = safEngine.formatHexDump(bytes)
                    _filesState.update {
                        it.copy(
                            inspector = FileInspectorState(
                                node = node,
                                textContent = text,
                                hexContent = hex,
                                isBinary = isBin
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _filesState.update { it.copy(error = "Cannot read file: ${err.message}") }
                }
            )
        }
    }

    fun closeFileInspector() {
        _filesState.update { it.copy(inspector = null) }
    }

    fun saveInspectorFile(newText: String) {
        val inspector = _filesState.value.inspector ?: return
        if (inspector.node.sourceType == FileSourceType.SAF_MOUNT) return
        viewModelScope.launch {
            safEngine.writeLocalFile(inspector.node.path, newText).fold(
                onSuccess = {
                    _filesState.update {
                        it.copy(
                            inspector = inspector.copy(
                                textContent = newText,
                                hexContent = safEngine.formatHexDump(newText.toByteArray()),
                                statusMessage = "Saved to ${inspector.node.name}"
                            )
                        )
                    }
                    refreshFiles()
                },
                onFailure = { err ->
                    _filesState.update {
                        it.copy(inspector = inspector.copy(statusMessage = "Save failed: ${err.message}"))
                    }
                }
            )
        }
    }

    fun createNewWorkspaceFile(fileName: String) {
        val clean = fileName.trim().ifEmpty { return }
        val target = File(workspace.homeDir, clean)
        viewModelScope.launch {
            if (!target.exists()) {
                val starter = when {
                    clean.endsWith(".js") -> "console.log('Hello from AetherShell V8!');\n"
                    clean.endsWith(".py") -> "print('Hello from AetherShell PyLite!')\n"
                    clean.endsWith(".sh") -> "#!/system/bin/sh\necho 'Running script...'\n"
                    clean.endsWith(".sql") -> "SELECT 'Hello SQLite' AS msg;\n"
                    else -> ""
                }
                target.writeText(starter)
            }
            refreshFiles()
            openFileInspector(
                FileNode(
                    name = target.name,
                    path = target.absolutePath,
                    isDirectory = false,
                    sizeBytes = target.length(),
                    lastModified = target.lastModified(),
                    sourceType = FileSourceType.WORKSPACE
                )
            )
        }
    }

    fun importSafFileToWorkspace(node: FileNode) {
        viewModelScope.launch {
            safEngine.importSafNodeToWorkspace(node, workspace.homeDir).fold(
                onSuccess = { imported ->
                    _filesState.update {
                        it.copy(
                            inspector = it.inspector?.copy(statusMessage = "Imported to ~/home/${imported.name}")
                        )
                    }
                },
                onFailure = { err ->
                    _filesState.update {
                        it.copy(
                            inspector = it.inspector?.copy(statusMessage = "Import error: ${err.message}")
                        )
                    }
                }
            )
        }
    }

    fun runFileInTerminal(node: FileNode) {
        val filePath = node.path
        val cmd = when {
            filePath.endsWith(".js") -> "node \"$filePath\""
            filePath.endsWith(".py") -> "python \"$filePath\""
            filePath.endsWith(".sql") -> "sqlite3 demo.db -f \"$filePath\""
            filePath.endsWith(".sh") -> "sh \"$filePath\""
            filePath.endsWith(".json") -> "jq . \"$filePath\""
            else -> "cat \"$filePath\""
        }
        closeFileInspector()
        runCommand(cmd, switchToTerminal = true)
    }

    private fun appendLines(
        sessionId: String,
        newLines: List<TerminalLine>,
        addToHistory: String? = null,
        setRunning: Boolean? = null
    ) {
        updateSession(sessionId) { s ->
            val updatedLines = (s.lines + newLines).takeLast(600)
            val updatedHistory = if (addToHistory != null && s.history.lastOrNull() != addToHistory) {
                (s.history + addToHistory).takeLast(100)
            } else s.history
            s.copy(
                lines = updatedLines,
                history = updatedHistory,
                isRunning = setRunning ?: s.isRunning
            )
        }
    }

    private fun updateSession(sessionId: String, transform: (TerminalSession) -> TerminalSession) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) transform(it) else it }
        }
    }
}
