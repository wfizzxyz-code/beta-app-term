package com.example.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

enum class TerminalLineType {
    COMMAND,
    STDOUT,
    STDERR,
    SYSTEM,
    ACCENT,
    SUCCESS
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val type: TerminalLineType = TerminalLineType.STDOUT,
    val timestamp: Long = System.currentTimeMillis()
)

data class TerminalSession(
    val id: String,
    val title: String,
    val workingDir: String,
    val lines: List<TerminalLine> = emptyList(),
    val history: List<String> = emptyList(),
    val envVars: Map<String, String> = emptyMap(),
    val isRunning: Boolean = false,
    val rootMode: Boolean = false
)

enum class PackageCategory(val label: String) {
    RUNTIME("Runtimes"),
    NETWORK("Network & VPS"),
    DATABASE("Database"),
    UTILITIES("CLI Tools")
}

data class AetherPackage(
    val id: String,
    val name: String,
    val command: String,
    val version: String,
    val category: PackageCategory,
    val description: String,
    val sizeLabel: String,
    val isInstalled: Boolean = false,
    val isCoreBundled: Boolean = false,
    val sampleCommand: String = ""
)

enum class FileSourceType {
    WORKSPACE,
    ANDROID_FS,
    SAF_MOUNT
}

data class FileNode(
    val name: String,
    val path: String,
    val uriString: String? = null,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String = "",
    val isReadable: Boolean = true,
    val sourceType: FileSourceType
)

data class MountedFolder(
    val uriString: String,
    val displayName: String
)

data class RootStatus(
    val hasSuBinary: Boolean = false,
    val suPath: String? = null,
    val isRootGranted: Boolean = false,
    val currentIdOutput: String = "uid=unknown",
    val selinuxMode: String = "Enforcing"
)

data class NetworkInterfaceInfo(
    val name: String,
    val ipv4: List<String>,
    val ipv6: List<String>,
    val isUp: Boolean
)

data class VpsLogEntry(
    val id: Long,
    val timestamp: String,
    val method: String,
    val path: String,
    val statusCode: Int,
    val remoteAddr: String
)

data class NetworkStatus(
    val publicIp: String = "Checking...",
    val ispInfo: String = "—",
    val locationInfo: String = "—",
    val isLoadingPublicIp: Boolean = false,
    val publicIpError: String? = null,
    val interfaces: List<NetworkInterfaceInfo> = emptyList(),
    val vpsRunning: Boolean = false,
    val vpsPort: Int = 8080,
    val vpsServeDir: String = "",
    val vpsLogs: List<VpsLogEntry> = emptyList()
)

enum class BackdropStyle(val label: String) {
    AETHER_ART("Aether Silk"),
    AURORA_MESH("Aurora Mesh"),
    CYBER_PRISM("Cyber Prism"),
    DEEP_VOID("Obsidian Void"),
    CUSTOM_WALLPAPER("Custom Photo")
}

enum class CursorStyle(val label: String) {
    BLOCK("Block"),
    BAR("Bar"),
    UNDERLINE("Underline")
}

data class ThemePreset(
    val id: String,
    val name: String,
    val accentColor: Color,
    val secondaryColor: Color,
    val backdropStyle: BackdropStyle
)

val DefaultThemePresets = listOf(
    ThemePreset(
        id = "cyan_ice",
        name = "Cyan Ice",
        accentColor = Color(0xFF38F2FF),
        secondaryColor = Color(0xFF7B61FF),
        backdropStyle = BackdropStyle.AETHER_ART
    ),
    ThemePreset(
        id = "violet_prism",
        name = "Violet Prism",
        accentColor = Color(0xFFC084FC),
        secondaryColor = Color(0xFF38BDF8),
        backdropStyle = BackdropStyle.AURORA_MESH
    ),
    ThemePreset(
        id = "emerald_matrix",
        name = "Emerald Glass",
        accentColor = Color(0xFF34D399),
        secondaryColor = Color(0xFF06B6D4),
        backdropStyle = BackdropStyle.CYBER_PRISM
    ),
    ThemePreset(
        id = "amber_solar",
        name = "Solar Amber",
        accentColor = Color(0xFFFBBF24),
        secondaryColor = Color(0xFFF472B6),
        backdropStyle = BackdropStyle.AURORA_MESH
    ),
    ThemePreset(
        id = "crimson_frost",
        name = "Crimson Frost",
        accentColor = Color(0xFFFB7185),
        secondaryColor = Color(0xFFA855F7),
        backdropStyle = BackdropStyle.CYBER_PRISM
    ),
    ThemePreset(
        id = "arctic_mono",
        name = "Arctic Frosted",
        accentColor = Color(0xFFE2E8F0),
        secondaryColor = Color(0xFF64748B),
        backdropStyle = BackdropStyle.DEEP_VOID
    )
)

data class GlassThemeConfig(
    val presetId: String = "cyan_ice",
    val accentColorArgb: Long = Color(0xFF38F2FF).toArgb().toLong() and 0xFFFFFFFFL,
    val secondaryColorArgb: Long = Color(0xFF7B61FF).toArgb().toLong() and 0xFFFFFFFFL,
    val glassAlpha: Float = 0.28f,
    val borderGlowAlpha: Float = 0.42f,
    val blurIntensity: Float = 14f,
    val backdropStyle: BackdropStyle = BackdropStyle.AETHER_ART,
    val customWallpaperPath: String? = null,
    val wallpaperDimAlpha: Float = 0.38f,
    val wallpaperRevision: Long = 0L,
    val terminalFontSizeSp: Float = 13.5f,
    val cursorStyle: CursorStyle = CursorStyle.BLOCK
) {
    val accentColor: Color get() = Color(accentColorArgb.toInt())
    val secondaryColor: Color get() = Color(secondaryColorArgb.toInt())
}

data class UserProfileConfig(
    val username: String = "aether",
    val hostname: String = "aether-node-01",
    val roleTitle: String = "Root Operator",
    val bio: String = "Mobile Liquid-Glass Shell & Pocket VPS Node"
)

data class SystemTelemetry(
    val manufacturer: String = "",
    val brand: String = "",
    val model: String = "",
    val deviceCode: String = "",
    val board: String = "",
    val hardware: String = "",
    val socModel: String = "",
    val socManufacturer: String = "",
    val cpuCores: Int = 1,
    val cpuMinGhz: Float = 0f,
    val cpuMaxGhz: Float = 0f,
    val cpuCurrentGhz: Float = 0f,
    val abis: String = "arm64-v8a",
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val storageFreeGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val batteryPercent: Int = -1,
    val batteryStatus: String = "Unknown",
    val batteryPlugged: String = "Battery",
    val batteryTempC: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batteryTech: String = "—",
    val batteryHealth: String = "Good",
    val androidVersion: String = "",
    val securityPatch: String = "",
    val buildNumber: String = "",
    val kernelVersion: String = ""
)
