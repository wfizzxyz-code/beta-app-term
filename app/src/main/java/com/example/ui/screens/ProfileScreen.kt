package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.RootStatus
import com.example.model.SystemTelemetry
import com.example.model.UserProfileConfig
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
fun ProfileScreen(
    profile: UserProfileConfig,
    telemetry: SystemTelemetry,
    rootStatus: RootStatus,
    sessionCount: Int,
    homeDirPath: String,
    onSaveProfile: (UserProfileConfig) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onRunCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    var showEditDialog by remember { mutableStateOf(false) }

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
                        text = "Node Profile & Device Specs",
                        style = MaterialTheme.typography.headlineSmall,
                        color = IceWhite
                    )
                    Text(
                        text = "Full SoC, GHz clock, battery health, OS & operator identity",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistGrey
                    )
                }
                IconButton(
                    onClick = onRefreshTelemetry,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_telemetry_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh telemetry",
                        tint = glassConfig.accentColor
                    )
                }
            }
        }

        // Operator Identity Card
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
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(glassConfig.accentColor, glassConfig.secondaryColor)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = profile.username.take(2).uppercase().ifBlank { "AE" },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepObsidian
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${profile.username}@${profile.hostname}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = IceWhite
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GlassStatusBadge(label = profile.roleTitle, accent = glassConfig.accentColor)
                                GlassStatusBadge(
                                    label = if (rootStatus.isRootGranted) "ROOT" else "USER",
                                    accent = if (rootStatus.isRootGranted) CoralAlert else EmeraldGlow
                                )
                            }
                        }

                        IconButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit profile",
                                tint = glassConfig.accentColor
                            )
                        }
                    }

                    Text(
                        text = profile.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistGrey
                    )
                    Text(
                        text = "Home: $homeDirPath • Sessions: $sessionCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = glassConfig.accentColor
                    )
                }
            }
        }

        // Complete Phone Model & OS Diagnostics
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
                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = glassConfig.accentColor)
                        Text(
                            text = "Device & OS Identity",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    SpecRow("Model", "${telemetry.manufacturer} ${telemetry.model} (${telemetry.brand})")
                    SpecRow("Codename / Board", "${telemetry.deviceCode} • board: ${telemetry.board}")
                    SpecRow("Android OS", telemetry.androidVersion)
                    if (telemetry.securityPatch.isNotBlank()) {
                        SpecRow("Security Patch", telemetry.securityPatch)
                    }
                    SpecRow("Build ID", telemetry.buildNumber)
                    if (telemetry.kernelVersion.isNotBlank()) {
                        SpecRow("Kernel", telemetry.kernelVersion)
                    }
                    SpecRow("SELinux / UID", "${rootStatus.selinuxMode} • ${rootStatus.currentIdOutput}")
                }
            }
        }

        // Chipset, CPU GHz, RAM & Storage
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.DeveloperBoard, contentDescription = null, tint = glassConfig.secondaryColor)
                        Text(
                            text = "Chipset, CPU Clock & Memory",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    val socDisplay = listOf(telemetry.socManufacturer, telemetry.socModel)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { telemetry.hardware }
                    SpecRow("Chipset / SoC", socDisplay)
                    SpecRow("Hardware", telemetry.hardware)
                    SpecRow("CPU Cores", "${telemetry.cpuCores} Cores")

                    val freqText = when {
                        telemetry.cpuMaxGhz > 0f -> String.format(
                            "%.2f – %.2f GHz (Now: %.2f GHz)",
                            telemetry.cpuMinGhz,
                            telemetry.cpuMaxGhz,
                            telemetry.cpuCurrentGhz
                        )
                        else -> "Governor managed by kernel"
                    }
                    SpecRow("CPU Frequency", freqText, valueColor = glassConfig.accentColor)
                    SpecRow("Supported ABIs", telemetry.abis)

                    // RAM Bar
                    val ramProgress = if (telemetry.ramTotalMb > 0) {
                        (telemetry.ramUsedMb.toFloat() / telemetry.ramTotalMb.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = glassConfig.accentColor, modifier = Modifier.size(14.dp))
                                Text("System RAM", style = MaterialTheme.typography.labelMedium, color = IceWhite)
                            }
                            Text(
                                "${telemetry.ramUsedMb} MB / ${telemetry.ramTotalMb} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = glassConfig.accentColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ramProgress },
                            color = glassConfig.accentColor,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    // Storage Bar
                    val usedStorage = (telemetry.storageTotalGb - telemetry.storageFreeGb).coerceAtLeast(0f)
                    val diskProgress = if (telemetry.storageTotalGb > 0f) {
                        (usedStorage / telemetry.storageTotalGb).coerceIn(0f, 1f)
                    } else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Storage, contentDescription = null, tint = glassConfig.secondaryColor, modifier = Modifier.size(14.dp))
                                Text("Internal Storage", style = MaterialTheme.typography.labelMedium, color = IceWhite)
                            }
                            Text(
                                String.format("%.1f GB free / %.1f GB", telemetry.storageFreeGb, telemetry.storageTotalGb),
                                style = MaterialTheme.typography.labelSmall,
                                color = glassConfig.secondaryColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = { diskProgress },
                            color = glassConfig.secondaryColor,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }

        // Battery Diagnostics Card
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
                    val batColor = when {
                        telemetry.batteryPercent in 0..20 -> CoralAlert
                        telemetry.batteryStatus == "Charging" -> EmeraldGlow
                        else -> glassConfig.accentColor
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = batColor)
                            Text(
                                text = "Battery & Power",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                        GlassStatusBadge(
                            label = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}% • ${telemetry.batteryStatus}" else telemetry.batteryStatus,
                            accent = batColor
                        )
                    }

                    val batProgress = if (telemetry.batteryPercent >= 0) (telemetry.batteryPercent / 100f).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(
                        progress = { batProgress },
                        color = batColor,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                    )

                    SpecRow("Power Source", telemetry.batteryPlugged)
                    SpecRow(
                        "Temperature",
                        String.format("%.1f °C", telemetry.batteryTempC),
                        valueColor = if (telemetry.batteryTempC >= 42f) AmberWarn else IceWhite
                    )
                    SpecRow("Voltage", "${telemetry.batteryVoltageMv} mV (${String.format("%.2f V", telemetry.batteryVoltageMv / 1000f)})")
                    SpecRow("Health / Tech", "${telemetry.batteryHealth} • ${telemetry.batteryTech}")
                }
            }
        }

        // Quick Node Macros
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = EmeraldGlow)
                        Text(
                            text = "Quick Node & System Checks",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    val macros = listOf(
                        "Check Node & npm" to "node -v && npm -v",
                        "Install npm lodash" to "npm install lodash",
                        "Browse /sdcard" to "cd /sdcard && ls",
                        "Check Python & SQLite" to "python -V && sqlite3 --version",
                        "System Neofetch" to "neofetch",
                        "Inspect Public IP" to "publicip"
                    )

                    macros.forEach { (title, cmd) ->
                        Surface(
                            onClick = { onRunCommand(cmd) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("macro_${title.lowercase().replace(' ', '_')}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.labelLarge, color = IceWhite)
                                    Text(cmd, style = MaterialTheme.typography.labelSmall, color = glassConfig.accentColor)
                                }
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Run $title",
                                    tint = glassConfig.accentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        var username by remember { mutableStateOf(profile.username) }
        var hostname by remember { mutableStateOf(profile.hostname) }
        var role by remember { mutableStateOf(profile.roleTitle) }
        var bio by remember { mutableStateOf(profile.bio) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Operator Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = hostname,
                        onValueChange = { hostname = it },
                        label = { Text("Node Hostname") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = role,
                        onValueChange = { role = it },
                        label = { Text("Role Badge") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Bio / Node Note") },
                        maxLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditDialog = false
                        onSaveProfile(
                            UserProfileConfig(
                                username = username.trim().ifBlank { "aether" },
                                hostname = hostname.trim().ifBlank { "aether-node-01" },
                                roleTitle = role.trim().ifBlank { "Operator" },
                                bio = bio.trim()
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = glassConfig.accentColor, contentColor = DeepObsidian)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SpecRow(
    label: String,
    value: String,
    valueColor: Color = IceWhite
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MistGrey,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = valueColor
        )
    }
}
