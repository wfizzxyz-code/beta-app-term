package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.model.SystemTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class HardwareTelemetryCollector(private val context: Context) {

    suspend fun collect(): SystemTelemetry = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = stat.totalBytes / (1024f * 1024f * 1024f)
        val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)

        val (minGhz, maxGhz, curGhz) = readCpuFrequenciesGhz()
        val cpuInfoHardware = readCpuInfoField("Hardware")
            ?: readCpuInfoField("model name")
            ?: readCpuInfoField("Processor")
            ?: ""

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it != Build.UNKNOWN && it.isNotBlank() } ?: cpuInfoHardware.ifBlank { Build.HARDWARE }
        } else {
            cpuInfoHardware.ifBlank { Build.HARDWARE }
        }
        val socMfg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.takeIf { it != Build.UNKNOWN && it.isNotBlank() } ?: ""
        } else {
            ""
        }

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val statusCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val statusStr = when (statusCode) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val pluggedCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val pluggedStr = when (pluggedCode) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Adapter"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "On Battery"
        }

        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tech = batteryIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val healthStr = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Good"
        }

        val secPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH
        } else ""

        SystemTelemetry(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            deviceCode = Build.DEVICE,
            board = Build.BOARD,
            hardware = Build.HARDWARE,
            socModel = socModel,
            socManufacturer = socMfg,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuMinGhz = minGhz,
            cpuMaxGhz = maxGhz,
            cpuCurrentGhz = curGhz,
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            storageFreeGb = freeGb,
            storageTotalGb = totalGb,
            batteryPercent = pct,
            batteryStatus = statusStr,
            batteryPlugged = pluggedStr,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            batteryTech = tech,
            batteryHealth = healthStr,
            androidVersion = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            securityPatch = secPatch,
            buildNumber = Build.DISPLAY,
            kernelVersion = readKernelVersion()
        )
    }

    private fun readCpuFrequenciesGhz(): Triple<Float, Float, Float> {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        var minKhz = Long.MAX_VALUE
        var maxKhz = 0L
        var curMaxKhz = 0L

        for (i in 0 until cores) {
            val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
            readLongFile("$base/cpuinfo_min_freq")?.let { if (it in 1 until minKhz) minKhz = it }
            readLongFile("$base/cpuinfo_max_freq")?.let { if (it > maxKhz) maxKhz = it }
            readLongFile("$base/scaling_cur_freq")?.let { if (it > curMaxKhz) curMaxKhz = it }
        }

        val minG = if (minKhz == Long.MAX_VALUE) 0f else minKhz / 1_000_000f
        val maxG = if (maxKhz == 0L) 0f else maxKhz / 1_000_000f
        val curG = if (curMaxKhz == 0L) maxG else curMaxKhz / 1_000_000f
        return Triple(minG, maxG, curG)
    }

    private fun readLongFile(path: String): Long? = runCatching {
        val f = File(path)
        if (f.exists() && f.canRead()) f.readText().trim().toLongOrNull() else null
    }.getOrNull()

    private fun readCpuInfoField(key: String): String? = runCatching {
        val f = File("/proc/cpuinfo")
        if (!f.exists() || !f.canRead()) return null
        f.readLines().firstOrNull { it.trim().startsWith(key, ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun readKernelVersion(): String = runCatching {
        val procVersion = File("/proc/version")
        if (procVersion.exists() && procVersion.canRead()) {
            procVersion.readText().trim().substringBefore(" (").take(48)
        } else {
            System.getProperty("os.version") ?: ""
        }
    }.getOrDefault(System.getProperty("os.version") ?: "")
}
