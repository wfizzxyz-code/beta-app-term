package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FileNode
import com.example.model.FileSourceType
import com.example.model.MountedFolder
import com.example.ui.components.GlassStatusBadge
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassConfig
import com.example.ui.theme.MistGrey
import com.example.viewmodel.FileInspectorState
import com.example.viewmodel.FilesBrowserState

@Composable
fun FilesScreen(
    state: FilesBrowserState,
    onSetSourceMode: (FileSourceType) -> Unit,
    onSafFolderPicked: (android.net.Uri?) -> Unit,
    onSingleFilePicked: (android.net.Uri?) -> Unit,
    onSelectMountedFolder: (MountedFolder) -> Unit,
    onNavigateInto: (FileNode) -> Unit,
    onNavigateUp: () -> Unit,
    onJumpLocalPath: (String) -> Unit,
    onRefresh: () -> Unit,
    onCloseInspector: () -> Unit,
    onSaveInspector: (String) -> Unit,
    onImportSafToWorkspace: (FileNode) -> Unit,
    onRunFileInTerminal: (FileNode) -> Unit,
    onCreateNewFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = onSafFolderPicked
    )
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onSingleFilePicked
    )

    var showCreateDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("script.js") }

    if (state.inspector != null) {
        BackHandler { onCloseInspector() }
        FileInspectorOverlay(
            inspector = state.inspector,
            onBack = onCloseInspector,
            onSave = onSaveInspector,
            onImportToWorkspace = { onImportSafToWorkspace(state.inspector.node) },
            onRunInTerminal = { onRunFileInTerminal(state.inspector.node) },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Android File & Data Reader",
                    style = MaterialTheme.typography.headlineSmall,
                    color = IceWhite
                )
                Text(
                    text = "Browse Workspace, Android FS, or mount any device folder via SAF",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistGrey
                )
            }
            Row {
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("create_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create workspace file",
                        tint = glassConfig.accentColor
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_files_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh directory",
                        tint = IceWhite
                    )
                }
            }
        }

        // Source Mode Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SourceTabChip(
                label = "Workspace (~/home)",
                selected = state.sourceMode == FileSourceType.WORKSPACE,
                onClick = { onSetSourceMode(FileSourceType.WORKSPACE) },
                testTag = "source_tab_workspace"
            )
            SourceTabChip(
                label = "Android FS",
                selected = state.sourceMode == FileSourceType.ANDROID_FS,
                onClick = { onSetSourceMode(FileSourceType.ANDROID_FS) },
                testTag = "source_tab_android_fs"
            )
            SourceTabChip(
                label = "SAF Mounts (${state.mountedFolders.size})",
                selected = state.sourceMode == FileSourceType.SAF_MOUNT,
                onClick = { onSetSourceMode(FileSourceType.SAF_MOUNT) },
                testTag = "source_tab_saf"
            )
        }

        // SAF Action Bar / Android Quick Paths
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { folderPicker.launch(null) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = glassConfig.accentColor.copy(alpha = 0.20f),
                    contentColor = glassConfig.accentColor
                ),
                border = BorderStroke(1.dp, glassConfig.accentColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("mount_saf_folder_button")
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mount Folder")
            }

            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = IceWhite),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("pick_any_file_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open File")
            }

            if (state.sourceMode == FileSourceType.ANDROID_FS) {
                listOf("/sdcard", "/sdcard/Download", "/system/bin", "/proc").forEach { quickPath ->
                    Surface(
                        onClick = { onJumpLocalPath(quickPath) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.testTag("jump_path_$quickPath")
                    ) {
                        Text(
                            text = quickPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MistGrey,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Mounted SAF folder selector
        if (state.sourceMode == FileSourceType.SAF_MOUNT && state.mountedFolders.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.mountedFolders.forEach { folder ->
                    val active = folder.uriString == state.currentSafTreeUri
                    Surface(
                        onClick = { onSelectMountedFolder(folder) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) glassConfig.secondaryColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (active) glassConfig.secondaryColor else Color.White.copy(alpha = 0.14f)
                        )
                    ) {
                        Text(
                            text = folder.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Breadcrumb bar + Up button
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateUp,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("navigate_up_dir_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Parent folder",
                        tint = glassConfig.accentColor
                    )
                }
                Spacer(Modifier.width(6.dp))
                val crumb = when (state.sourceMode) {
                    FileSourceType.SAF_MOUNT -> {
                        val activeFolder = state.mountedFolders.find { it.uriString == state.currentSafTreeUri }?.displayName ?: "No SAF folder mounted"
                        val sub = state.safStack.joinToString("/") { it.second }
                        if (sub.isEmpty()) "SAF://$activeFolder" else "SAF://$activeFolder/$sub"
                    }
                    else -> state.currentLocalDir
                }
                Text(
                    text = crumb,
                    style = MaterialTheme.typography.labelMedium,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // File List
        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            if (state.nodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = glassConfig.accentColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (state.sourceMode == FileSourceType.SAF_MOUNT && state.mountedFolders.isEmpty()) {
                                "Tap 'Mount Folder' above to grant SAF read access to Documents, Downloads, or Internal Storage."
                            } else {
                                "Directory is empty or unreadable by sandbox."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistGrey
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.nodes, key = { it.path + (it.uriString ?: "") }) { node ->
                        Surface(
                            onClick = { onNavigateInto(node) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("file_node_${node.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        node.isDirectory -> Icons.Default.Folder
                                        node.name.endsWith(".js") || node.name.endsWith(".sh") || node.name.endsWith(".py") || node.name.endsWith(".sql") -> Icons.Default.Code
                                        else -> Icons.Default.Description
                                    },
                                    contentDescription = node.name,
                                    tint = if (node.isDirectory) glassConfig.accentColor else IceWhite.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = IceWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = if (node.isDirectory) "Directory" else formatBytes(node.sizeBytes)
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MistGrey
                                    )
                                }
                                if (!node.isReadable) {
                                    GlassStatusBadge(label = "LOCKED", accent = AmberWarn)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Workspace File") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Filename (.sh, .js, .py, .sql, .txt)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    showCreateDialog = false
                    onCreateNewFile(newFileName)
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SourceTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val glassConfig = LocalGlassConfig.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) glassConfig.accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, if (selected) glassConfig.accentColor else Color.White.copy(alpha = 0.14f)),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) glassConfig.accentColor else IceWhite
            )
        }
    }
}

@Composable
private fun FileInspectorOverlay(
    inspector: FileInspectorState,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    onImportToWorkspace: () -> Unit,
    onRunInTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    var viewTab by remember(inspector.node.path) { mutableIntStateOf(if (inspector.isBinary) 1 else 0) }
    var editableText by remember(inspector.node.path) { mutableStateOf(inspector.textContent) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("inspector_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to files",
                    tint = IceWhite
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = inspector.node.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = inspector.statusMessage ?: inspector.node.sourceType.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (inspector.statusMessage != null) EmeraldGlow else MistGrey
                )
            }

            if (inspector.node.sourceType == FileSourceType.SAF_MOUNT) {
                IconButton(
                    onClick = onImportToWorkspace,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("import_saf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Import to workspace",
                        tint = glassConfig.accentColor
                    )
                }
            } else {
                IconButton(
                    onClick = { onSave(editableText) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save file",
                        tint = EmeraldGlow
                    )
                }
                IconButton(
                    onClick = onRunInTerminal,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("run_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Run in terminal",
                        tint = glassConfig.accentColor
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceTabChip(
                label = "Text / Code",
                selected = viewTab == 0,
                onClick = { viewTab = 0 },
                testTag = "inspector_tab_text"
            )
            SourceTabChip(
                label = "Hex Dump",
                selected = viewTab == 1,
                onClick = { viewTab = 1 },
                testTag = "inspector_tab_hex"
            )
        }

        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            if (viewTab == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    if (inspector.node.sourceType == FileSourceType.WORKSPACE && !inspector.isBinary) {
                        BasicTextField(
                            value = editableText,
                            onValueChange = { editableText = it },
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = IceWhite
                            ),
                            cursorBrush = SolidColor(glassConfig.accentColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("file_editor_input")
                        )
                    } else {
                        Text(
                            text = inspector.textContent,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = IceWhite
                            )
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = inspector.hexContent,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = glassConfig.accentColor
                        )
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024f * 1024f))
}
