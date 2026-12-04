package com.example.engine

import com.example.model.RootStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class RootDetector {

    private val candidateSuPaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/magisk/.core/bin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/vendor/bin/su",
        "/apex/com.android.runtime/bin/su"
    )

    suspend fun inspectStatus(): RootStatus = withContext(Dispatchers.IO) {
        val foundPath = candidateSuPaths.firstOrNull { File(it).exists() }
            ?: runCatching {
                val proc = ProcessBuilder("/system/bin/sh", "-c", "which su")
                    .redirectErrorStream(true)
                    .start()
                proc.waitFor(2, TimeUnit.SECONDS)
                proc.inputStream.bufferedReader().readText().trim().takeIf { it.isNotEmpty() && !it.contains("not found") }
            }.getOrNull()

        val idOut = runShellSnippet("id") ?: "uid=unknown"
        val selinuxOut = runShellSnippet("getenforce") ?: "Enforcing (Restricted)"

        RootStatus(
            hasSuBinary = foundPath != null,
            suPath = foundPath,
            isRootGranted = idOut.contains("uid=0("),
            currentIdOutput = idOut,
            selinuxMode = selinuxOut
        )
    }

    suspend fun requestRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        val base = inspectStatus()
        val suBin = base.suPath ?: "su"
        val rootIdResult = runCatching {
            val proc = ProcessBuilder(suBin, "-c", "id")
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(6, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                null
            } else {
                val text = proc.inputStream.bufferedReader().readText().trim()
                if (proc.exitValue() == 0 && text.contains("uid=0")) text else null
            }
        }.getOrNull()

        base.copy(
            isRootGranted = rootIdResult != null,
            currentIdOutput = rootIdResult ?: base.currentIdOutput
        )
    }

    private fun runShellSnippet(cmd: String): String? = runCatching {
        val proc = ProcessBuilder("/system/bin/sh", "-c", cmd)
            .redirectErrorStream(true)
            .start()
        proc.waitFor(2, TimeUnit.SECONDS)
        proc.inputStream.bufferedReader().readText().trim().ifEmpty { null }
    }.getOrNull()
}
