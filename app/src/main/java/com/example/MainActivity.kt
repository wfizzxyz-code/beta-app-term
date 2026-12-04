package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.NetworkVpsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.ThemeCustomizerScreen
import com.example.ui.theme.AetherShellTheme
import com.example.ui.theme.MistGrey
import com.example.viewmodel.AetherTab
import com.example.viewmodel.AetherViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AetherViewModel = viewModel()
            val glassConfig by vm.themeConfig.collectAsStateWithLifecycle()

            AetherShellTheme(glassConfig = glassConfig) {
                AetherShellApp(vm = vm)
            }
        }
    }
}

private data class NavDestination(
    val tab: AetherTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NavItems = listOf(
    NavDestination(AetherTab.TERMINAL, "Console", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    NavDestination(AetherTab.FILES, "Files", Icons.Filled.Folder, Icons.Outlined.Folder),
    NavDestination(AetherTab.NETWORK, "Network", Icons.Filled.Public, Icons.Outlined.Public),
    NavDestination(AetherTab.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person),
    NavDestination(AetherTab.THEME, "Glass", Icons.Filled.Palette, Icons.Outlined.Palette)
)

@Composable
fun AetherShellApp(vm: AetherViewModel) {
    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val glassConfig by vm.themeConfig.collectAsStateWithLifecycle()
    val userProfile by vm.userProfile.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeSessionId.collectAsStateWithLifecycle()
    val rootStatus by vm.rootStatus.collectAsStateWithLifecycle()
    val filesState by vm.filesState.collectAsStateWithLifecycle()
    val networkStatus by vm.networkStatus.collectAsStateWithLifecycle()

    if (selectedTab != AetherTab.TERMINAL && filesState.inspector == null) {
        BackHandler { vm.selectTab(AetherTab.TERMINAL) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidGlassBackdrop(config = glassConfig)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            val isWide = maxWidth >= 700.dp

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = Color(0xFF0A101E).copy(alpha = (glassConfig.glassAlpha + 0.16f).coerceIn(0.25f, 0.85f)),
                        border = BorderStroke(1.dp, glassConfig.accentColor.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxHeight()
                            .navigationBarsPadding()
                    ) {
                        NavigationRail(
                            containerColor = Color.Transparent,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            NavItems.forEach { item ->
                                val selected = selectedTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { vm.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = glassConfig.accentColor,
                                        selectedTextColor = glassConfig.accentColor,
                                        indicatorColor = glassConfig.accentColor.copy(alpha = 0.18f),
                                        unselectedIconColor = MistGrey,
                                        unselectedTextColor = MistGrey
                                    ),
                                    modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                            AetherTabContent(
                                selectedTab = selectedTab,
                                vm = vm,
                                sessions = sessions,
                                activeSessionId = activeSessionId,
                                rootStatus = rootStatus,
                                userProfile = userProfile,
                                telemetry = telemetry,
                                filesState = filesState,
                                networkStatus = networkStatus,
                                glassConfig = glassConfig
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        AetherTabContent(
                            selectedTab = selectedTab,
                            vm = vm,
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            rootStatus = rootStatus,
                            userProfile = userProfile,
                            telemetry = telemetry,
                            filesState = filesState,
                            networkStatus = networkStatus,
                            glassConfig = glassConfig
                        )
                    }

                    // Translucent Liquid Glass Bottom Navigation Bar
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .navigationBarsPadding(),
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF0A1120).copy(alpha = (glassConfig.glassAlpha + 0.22f).coerceIn(0.32f, 0.88f)),
                        border = BorderStroke(
                            1.dp,
                            glassConfig.accentColor.copy(alpha = (glassConfig.borderGlowAlpha * 0.7f).coerceIn(0.18f, 0.55f))
                        )
                    ) {
                        NavigationBar(
                            containerColor = Color.Transparent,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            tonalElevation = 0.dp
                        ) {
                            NavItems.forEach { item ->
                                val selected = selectedTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { vm.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = glassConfig.accentColor,
                                        selectedTextColor = glassConfig.accentColor,
                                        indicatorColor = glassConfig.accentColor.copy(alpha = 0.18f),
                                        unselectedIconColor = MistGrey,
                                        unselectedTextColor = MistGrey
                                    ),
                                    modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AetherTabContent(
    selectedTab: AetherTab,
    vm: AetherViewModel,
    sessions: List<com.example.model.TerminalSession>,
    activeSessionId: String,
    rootStatus: com.example.model.RootStatus,
    userProfile: com.example.model.UserProfileConfig,
    telemetry: com.example.model.SystemTelemetry,
    filesState: com.example.viewmodel.FilesBrowserState,
    networkStatus: com.example.model.NetworkStatus,
    glassConfig: com.example.model.GlassThemeConfig
) {
    when (selectedTab) {
        AetherTab.TERMINAL -> TerminalScreen(
            sessions = sessions,
            activeSessionId = activeSessionId,
            rootStatus = rootStatus,
            profile = userProfile,
            telemetry = telemetry,
            networkStatus = networkStatus,
            homeDirPath = vm.workspace.homeDir.absolutePath,
            onSelectSession = vm::selectSession,
            onNewSession = vm::createNewSession,
            onCloseSession = vm::closeSession,
            onRunCommand = { vm.runCommand(it) },
            onInterrupt = vm::interruptCommand,
            onToggleRoot = vm::toggleRootMode
        )
        AetherTab.FILES -> FilesScreen(
            state = filesState,
            onSetSourceMode = vm::setFileSourceMode,
            onSafFolderPicked = vm::onSafFolderPicked,
            onSingleFilePicked = vm::onSingleFilePicked,
            onSelectMountedFolder = vm::selectMountedFolder,
            onNavigateInto = vm::navigateInto,
            onNavigateUp = vm::navigateUpDirectory,
            onJumpLocalPath = vm::jumpLocalPath,
            onRefresh = vm::refreshFiles,
            onCloseInspector = vm::closeFileInspector,
            onSaveInspector = vm::saveInspectorFile,
            onImportSafToWorkspace = vm::importSafFileToWorkspace,
            onRunFileInTerminal = vm::runFileInTerminal,
            onCreateNewFile = vm::createNewWorkspaceFile
        )
        AetherTab.NETWORK -> NetworkVpsScreen(
            networkStatus = networkStatus,
            rootStatus = rootStatus,
            onRefreshNetwork = vm::refreshNetwork,
            onToggleVps = vm::toggleVpsServer,
            onVerifyRoot = { vm.runCommand("su", switchToTerminal = true) },
            onRunCommand = { cmd -> vm.runCommand(cmd, switchToTerminal = true) }
        )
        AetherTab.PROFILE -> ProfileScreen(
            profile = userProfile,
            telemetry = telemetry,
            rootStatus = rootStatus,
            sessionCount = sessions.size,
            homeDirPath = vm.workspace.homeDir.absolutePath,
            onSaveProfile = vm::saveUserProfile,
            onRefreshTelemetry = vm::refreshTelemetry,
            onRunCommand = { cmd -> vm.runCommand(cmd, switchToTerminal = true) }
        )
        AetherTab.THEME -> ThemeCustomizerScreen(
            config = glassConfig,
            onUpdateConfig = vm::updateThemeConfig,
            onPickCustomWallpaper = vm::setCustomWallpaper,
            onClearCustomWallpaper = vm::clearCustomWallpaper
        )
    }
}
