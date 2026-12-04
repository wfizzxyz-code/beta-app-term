package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CursorStyle
import com.example.model.NetworkStatus
import com.example.model.RootStatus
import com.example.model.SystemTelemetry
import com.example.model.TerminalLineType
import com.example.model.TerminalSession
import com.example.model.UserProfileConfig
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassConfig
import com.example.ui.theme.MistGrey

@Composable
fun TerminalScreen(
    sessions: List<TerminalSession>,
    activeSessionId: String,
    rootStatus: RootStatus,
    profile: UserProfileConfig,
    telemetry: SystemTelemetry,
    networkStatus: NetworkStatus,
    homeDirPath: String,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    onRunCommand: (String) -> Unit,
    onInterrupt: () -> Unit,
    onToggleRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val activeSession = sessions.find { it.id == activeSessionId } ?: sessions.first()
    var commandText by remember(activeSessionId) { mutableStateOf("") }
    var historyPointer by remember(activeSessionId) { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(activeSession.lines.size, activeSessionId) {
        if (activeSession.lines.isNotEmpty()) {
            listState.animateScrollToItem(activeSession.lines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Pterodactyl-style Node Status + Multi-Session Header
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (activeSession.isRunning) AmberWarn else EmeraldGlow)
                        )
                        Text(
                            text = "${if (activeSession.rootMode) "root" else profile.username}@${profile.hostname}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Root / Shell Privilege Toggle
                    val rootColor = when {
                        activeSession.rootMode -> CoralAlert
                        rootStatus.hasSuBinary -> AmberWarn
                        else -> EmeraldGlow
                    }
                    Surface(
                        onClick = onToggleRoot,
                        shape = RoundedCornerShape(50),
                        color = rootColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, rootColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("root_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Root privilege status",
                                tint = rootColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = when {
                                    activeSession.rootMode -> "ROOT #"
                                    rootStatus.hasSuBinary -> "SU READY"
                                    else -> "SHELL"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = rootColor
                            )
                        }
                    }
                }

                // Mini Telemetry Bar (RAM, CPU, Public IP)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = glassConfig.accentColor, modifier = Modifier.size(13.dp))
                        Text(
                            text = "RAM ${telemetry.ramUsedMb}/${telemetry.ramTotalMb}MB • ${telemetry.cpuCores}c",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistGrey
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = glassConfig.secondaryColor, modifier = Modifier.size(13.dp))
                        Text(
                            text = "IP ${networkStatus.publicIp}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistGrey
                        )
                    }
                    if (networkStatus.vpsRunning) {
                        Text(
                            text = "HTTPd :${networkStatus.vpsPort} ON",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGlow
                        )
                    }
                }
            }
        }

        // Session Tabs Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sessions.forEach { session ->
                val selected = session.id == activeSession.id
                Surface(
                    onClick = { onSelectSession(session.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        glassConfig.accentColor.copy(alpha = 0.22f)
                    } else {
                        Color.White.copy(alpha = 0.06f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) glassConfig.accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("session_tab_${session.title}")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = if (sessions.size > 1) 4.dp else 10.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Terminal session ${session.title}",
                            tint = if (selected) glassConfig.accentColor else MistGrey,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = session.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) IceWhite else MistGrey
                        )
                        if (sessions.size > 1) {
                            IconButton(
                                onClick = { onCloseSession(session.id) },
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("close_session_${session.title}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close session ${session.title}",
                                    tint = MistGrey,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onNewSession,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("new_session_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "New terminal session",
                    tint = glassConfig.accentColor
                )
            }
        }

        // Main Translucent Glass Console Output
        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val displayDir = activeSession.workingDir.replace(homeDirPath, "~")
                    Text(
                        text = "pwd: $displayDir",
                        style = MaterialTheme.typography.labelSmall,
                        color = glassConfig.accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { onRunCommand("clear") },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("clear_terminal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear terminal output",
                            tint = MistGrey,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                SelectionContainer(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(activeSession.lines, key = { it.id }) { line ->
                            val color = when (line.type) {
                                TerminalLineType.COMMAND -> glassConfig.accentColor
                                TerminalLineType.STDOUT -> IceWhite.copy(alpha = 0.94f)
                                TerminalLineType.STDERR -> CoralAlert
                                TerminalLineType.SYSTEM -> MistGrey
                                TerminalLineType.ACCENT -> glassConfig.secondaryColor.copy(alpha = 0.95f)
                                TerminalLineType.SUCCESS -> EmeraldGlow
                            }
                            Text(
                                text = line.text,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = if (line.type == TerminalLineType.COMMAND) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = glassConfig.terminalFontSizeSp.sp,
                                    lineHeight = (glassConfig.terminalFontSizeSp * 1.38f).sp
                                ),
                                color = color
                            )
                        }
                    }
                }
            }
        }

        // Termux-style Extra Keys Bar
        val quickKeys = listOf(
            "↑" to {
                val hist = activeSession.history
                if (hist.isNotEmpty()) {
                    val nextPtr = (historyPointer + 1).coerceAtMost(hist.lastIndex)
                    historyPointer = nextPtr
                    commandText = hist[hist.lastIndex - nextPtr]
                }
            },
            "↓" to {
                val hist = activeSession.history
                if (historyPointer > 0) {
                    historyPointer -= 1
                    commandText = hist[hist.lastIndex - historyPointer]
                } else {
                    historyPointer = -1
                    commandText = ""
                }
            },
            "node -v" to { onRunCommand("node -v") },
            "npm -v" to { onRunCommand("npm -v") },
            "ls -la" to { onRunCommand("ls -la") },
            "publicip" to { onRunCommand("publicip") },
            "neofetch" to { onRunCommand("neofetch") },
            "|" to { commandText += " | " },
            "/" to { commandText += "/" },
            "~" to { commandText += "~/" },
            "-" to { commandText += "-" },
            "serve" to { onRunCommand("serve 8080") }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickKeys.forEach { (label, action) ->
                Surface(
                    onClick = action,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, glassConfig.accentColor.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("extra_key_$label")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite
                        )
                    }
                }
            }
        }

        // Command Input Dock
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            alphaMultiplier = 1.25f
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val promptGlyph = when (glassConfig.cursorStyle) {
                    CursorStyle.BLOCK -> if (activeSession.rootMode) "#▊" else "\$▊"
                    CursorStyle.BAR -> if (activeSession.rootMode) "#|" else "\$|"
                    CursorStyle.UNDERLINE -> if (activeSession.rootMode) "#_" else "\$_"
                }
                Text(
                    text = promptGlyph,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = glassConfig.terminalFontSizeSp.sp
                    ),
                    color = if (activeSession.rootMode) CoralAlert else glassConfig.accentColor
                )
                Spacer(Modifier.width(8.dp))

                Box(modifier = Modifier.weight(1f)) {
                    if (commandText.isEmpty()) {
                        Text(
                            text = "node -v, npm install, python -V, ls, curl…",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = glassConfig.terminalFontSizeSp.sp
                            ),
                            color = MistGrey.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = glassConfig.terminalFontSizeSp.sp,
                            color = IceWhite
                        ),
                        cursorBrush = SolidColor(glassConfig.accentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val cmd = commandText
                                commandText = ""
                                historyPointer = -1
                                onRunCommand(cmd)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("terminal_command_input")
                    )
                }

                AnimatedVisibility(visible = activeSession.isRunning) {
                    IconButton(
                        onClick = onInterrupt,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("interrupt_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop running process",
                            tint = CoralAlert
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val cmd = commandText
                        commandText = ""
                        historyPointer = -1
                        onRunCommand(cmd)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("send_command_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Execute command",
                        tint = glassConfig.accentColor
                    )
                }
            }
        }
    }
}
