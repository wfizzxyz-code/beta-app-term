package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.NetworkStatus
import com.example.model.RootStatus
import com.example.ui.components.GlassStatusBadge
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassConfig
import com.example.ui.theme.MistGrey

@Composable
fun NetworkVpsScreen(
    networkStatus: NetworkStatus,
    rootStatus: RootStatus,
    onRefreshNetwork: () -> Unit,
    onToggleVps: (Int) -> Unit,
    onVerifyRoot: () -> Unit,
    onRunCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    var selectedPort by remember(networkStatus.vpsPort) { mutableIntStateOf(networkStatus.vpsPort) }
    var copiedMessage by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Network & Pocket VPS",
                        style = MaterialTheme.typography.headlineSmall,
                        color = IceWhite
                    )
                    Text(
                        text = "Public IP telemetry, local HTTPd server, and Root kernel audit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistGrey
                    )
                }
                IconButton(
                    onClick = onRefreshNetwork,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_network_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh network info",
                        tint = glassConfig.accentColor
                    )
                }
            }
        }

        // Public IP Card
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = "Public IP",
                                tint = glassConfig.accentColor
                            )
                            Text(
                                text = "Public Egress IP",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                        GlassStatusBadge(
                            label = if (networkStatus.isLoadingPublicIp) "SYNCING" else "LIVE",
                            accent = if (networkStatus.publicIpError != null) AmberWarn else EmeraldGlow
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = networkStatus.publicIp,
                            style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = glassConfig.accentColor
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Public IP", networkStatus.publicIp))
                                copiedMessage = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_public_ip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Public IP",
                                tint = IceWhite
                            )
                        }
                    }

                    Text(
                        text = if (copiedMessage) "Copied ${networkStatus.publicIp} to clipboard."
                        else "${networkStatus.ispInfo} • ${networkStatus.locationInfo}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (copiedMessage) EmeraldGlow else MistGrey
                    )

                    Text(
                        text = "Note: Mobile carriers and Wi-Fi routers place phones behind NAT/CGNAT. Outbound traffic uses this Public IP; inbound hosting binds locally unless routed via a reverse tunnel.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistGrey.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Pocket VPS HTTPd Server Card
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Dns,
                                contentDescription = "Pocket HTTPd VPS",
                                tint = glassConfig.secondaryColor
                            )
                            Text(
                                text = "Pocket VPS (HTTPd)",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                        GlassStatusBadge(
                            label = if (networkStatus.vpsRunning) "ONLINE :${networkStatus.vpsPort}" else "STOPPED",
                            accent = if (networkStatus.vpsRunning) EmeraldGlow else MistGrey
                        )
                    }

                    // Port selector chips
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(8080, 8888, 9000).forEach { port ->
                            val selected = selectedPort == port
                            Surface(
                                onClick = { if (!networkStatus.vpsRunning) selectedPort = port },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) glassConfig.accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (selected) glassConfig.accentColor else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.testTag("vps_port_$port")
                            ) {
                                Text(
                                    text = ":$port",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) glassConfig.accentColor else IceWhite,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onToggleVps(selectedPort) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (networkStatus.vpsRunning) CoralAlert else glassConfig.accentColor,
                                contentColor = DeepObsidian
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("toggle_vps_button")
                        ) {
                            Icon(
                                imageVector = if (networkStatus.vpsRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (networkStatus.vpsRunning) "Stop Server" else "Start Server",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (networkStatus.vpsRunning) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("http://127.0.0.1:${networkStatus.vpsPort}")
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                                border = BorderStroke(1.dp, glassConfig.accentColor),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glassConfig.accentColor),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_vps_browser_button")
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Preview")
                            }
                        }
                    }

                    if (networkStatus.vpsLogs.isNotEmpty()) {
                        Text(
                            text = "Recent HTTP Requests:",
                            style = MaterialTheme.typography.labelMedium,
                            color = glassConfig.accentColor
                        )
                        networkStatus.vpsLogs.take(5).forEach { log ->
                            Text(
                                text = "[${log.timestamp}] ${log.method} ${log.path} -> ${log.statusCode} (${log.remoteAddr})",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceWhite.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Root & Kernel Privilege Card
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Root Audit",
                                tint = if (rootStatus.isRootGranted) CoralAlert else AmberWarn
                            )
                            Text(
                                text = "Root & Kernel Privilege",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                        GlassStatusBadge(
                            label = when {
                                rootStatus.isRootGranted -> "UID 0 ROOT"
                                rootStatus.hasSuBinary -> "SU FOUND"
                                else -> "SANDBOXED"
                            },
                            accent = when {
                                rootStatus.isRootGranted -> CoralAlert
                                rootStatus.hasSuBinary -> AmberWarn
                                else -> glassConfig.accentColor
                            }
                        )
                    }

                    Text(
                        text = "id: ${rootStatus.currentIdOutput}",
                        style = MaterialTheme.typography.labelMedium,
                        color = IceWhite
                    )
                    Text(
                        text = "su binary: ${rootStatus.suPath ?: "Not installed on device"} • SELinux: ${rootStatus.selinuxMode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistGrey
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onVerifyRoot,
                            border = BorderStroke(1.dp, glassConfig.accentColor.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = glassConfig.accentColor),
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("verify_root_button")
                        ) {
                            Text("Test su Root Access")
                        }
                        OutlinedButton(
                            onClick = { onRunCommand("neofetch") },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = IceWhite),
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("run_neofetch_button")
                        ) {
                            Text("Run SysInfo")
                        }
                    }
                }
            }
        }

        // Local Interfaces Card
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lan,
                            contentDescription = "Network Interfaces",
                            tint = glassConfig.accentColor
                        )
                        Text(
                            text = "Device Interfaces (${networkStatus.interfaces.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    if (networkStatus.interfaces.isEmpty()) {
                        Text(
                            text = "No active network interfaces detected.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistGrey
                        )
                    }
                }
            }
        }

        items(networkStatus.interfaces, key = { it.name }) { iface ->
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = iface.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = glassConfig.accentColor
                        )
                        Text(
                            text = if (iface.isUp) "UP" else "DOWN",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (iface.isUp) EmeraldGlow else MistGrey
                        )
                    }
                    iface.ipv4.forEach { ip ->
                        Text(
                            text = "inet4 $ip",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceWhite
                        )
                    }
                    iface.ipv6.take(2).forEach { ip6 ->
                        Text(
                            text = "inet6 $ip6",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistGrey
                        )
                    }
                }
            }
        }
    }
}
