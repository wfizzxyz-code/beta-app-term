package com.example.data

import android.content.Context
import com.example.model.AetherPackage
import com.example.model.PackageCategory
import java.io.File

object PackageCatalog {
    val allPackages: List<AetherPackage> = listOf(
        AetherPackage(
            id = "core-sh",
            name = "Aether Core Shell",
            command = "sh",
            version = "1.0.4",
            category = PackageCategory.RUNTIME,
            description = "Native Android POSIX shell (/system/bin/sh + toybox) with pipeline & optional su root bridge.",
            sizeLabel = "Core",
            isCoreBundled = true,
            sampleCommand = "uname -a && id"
        ),
        AetherPackage(
            id = "node-v8",
            name = "NodeJS V8 Engine",
            command = "node",
            version = "20.11-v8",
            category = PackageCategory.RUNTIME,
            description = "On-device Chromium V8 JavaScript runtime with console capture and script file execution.",
            sizeLabel = "Engine",
            sampleCommand = "node -e \"console.log('Hello from V8:', 21 * 2)\""
        ),
        AetherPackage(
            id = "sqlite3",
            name = "SQLite3 CLI",
            command = "sqlite3",
            version = "3.45.0",
            category = PackageCategory.DATABASE,
            description = "Embedded Android SQLite database engine for running SQL scripts, schemas, and queries.",
            sizeLabel = "420 KB",
            sampleCommand = "sqlite3 demo.db \"SELECT name, role FROM users;\""
        ),
        AetherPackage(
            id = "curl-http",
            name = "cURL HTTP/TLS",
            command = "curl",
            version = "8.6.0-ok",
            category = PackageCategory.NETWORK,
            description = "Full TLS/HTTP client powered by OkHttp for REST APIs, headers, POST payloads, and downloads.",
            sizeLabel = "310 KB",
            sampleCommand = "curl -s https://api.ipify.org?format=json"
        ),
        AetherPackage(
            id = "vps-httpd",
            name = "Aether Mini-VPS HTTPd",
            command = "serve",
            version = "2.1.0",
            category = PackageCategory.NETWORK,
            description = "Multi-threaded local HTTP/1.1 server to host HTML/JS/files from your workspace like a pocket VPS.",
            sizeLabel = "180 KB",
            sampleCommand = "serve 8080"
        ),
        AetherPackage(
            id = "net-tools",
            name = "NetTools & PublicIP",
            command = "publicip",
            version = "1.9.2",
            category = PackageCategory.NETWORK,
            description = "Inspect public egress IPv4/ISP, local network interfaces, DNS lookup (dns), and ping diagnostics.",
            sizeLabel = "140 KB",
            sampleCommand = "publicip"
        ),
        AetherPackage(
            id = "jq-json",
            name = "JQ JSON Processor",
            command = "jq",
            version = "1.7.1",
            category = PackageCategory.UTILITIES,
            description = "Pretty-print, validate, and extract fields from JSON files and API responses.",
            sizeLabel = "95 KB",
            sampleCommand = "jq . package.json"
        ),
        AetherPackage(
            id = "aether-py",
            name = "PyLite Scripting",
            command = "python",
            version = "3.11-lite",
            category = PackageCategory.RUNTIME,
            description = "Lightweight expression & print/loop script runner for quick automation and math pipelines.",
            sizeLabel = "210 KB",
            sampleCommand = "python -c \"print('AetherShell', 2**10)\""
        ),
        AetherPackage(
            id = "hex-dump",
            name = "HexDump & Inspector",
            command = "xxd",
            version = "1.2.0",
            category = PackageCategory.UTILITIES,
            description = "Inspect raw binary/hex offsets of any workspace or SAF-mounted Android file.",
            sizeLabel = "64 KB",
            sampleCommand = "xxd welcome.sh"
        ),
        AetherPackage(
            id = "sys-bench",
            name = "SysInfo & Hardware",
            command = "neofetch",
            version = "1.4.0",
            category = PackageCategory.UTILITIES,
            description = "Display Android kernel, ABI, CPU cores, memory, storage, and AetherShell status banner.",
            sizeLabel = "48 KB",
            sampleCommand = "neofetch"
        )
    )
}

class WorkspaceInitializer(private val context: Context) {
    val rootDir: File get() = context.filesDir
    val homeDir: File get() = File(rootDir, "home")
    val prefixDir: File get() = File(rootDir, "usr")
    val binDir: File get() = File(prefixDir, "bin")
    val tmpDir: File get() = File(rootDir, "tmp")

    fun ensureInitialized() {
        homeDir.mkdirs()
        binDir.mkdirs()
        File(prefixDir, "etc").mkdirs()
        tmpDir.mkdirs()

        val welcomeSh = File(homeDir, "welcome.sh")
        if (!welcomeSh.exists()) {
            welcomeSh.writeText(
                """#!/system/bin/sh
echo "=== AetherShell Workspace ==="
echo "User   : $(id)"
echo "Kernel : $(uname -r)"
echo "PWD    : $(pwd)"
ls -la
"""
            )
        }

        val helloJs = File(homeDir, "hello.js")
        if (!helloJs.exists()) {
            helloJs.writeText(
                """// Run with: node hello.js
const host = "AetherShell V8";
const nums = [2, 4, 8, 16, 32];
const sum = nums.reduce((a, b) => a + b, 0);
console.log(host + " online!");
console.log("Powers sum =", sum);
({ engine: host, sum, timestamp: new Date().toISOString() });
"""
            )
        }

        val indexHtml = File(homeDir, "index.html")
        if (!indexHtml.exists()) {
            indexHtml.writeText(
                """<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <title>AetherShell Pocket VPS</title>
  <style>
    body { font-family: system-ui, sans-serif; background: #070B14; color: #E2E8F0; padding: 32px; }
    .glass { background: rgba(56, 242, 255, 0.08); border: 1px solid rgba(56, 242, 255, 0.35); border-radius: 16px; padding: 24px; max-width: 560px; }
    h1 { color: #38F2FF; margin-top: 0; }
  </style>
</head>
<body>
  <div class="glass">
    <h1>AetherShell HTTPd</h1>
    <p>Served directly from your Android device workspace.</p>
  </div>
</body>
</html>
"""
            )
        }

        val pkgJson = File(homeDir, "package.json")
        if (!pkgJson.exists()) {
            pkgJson.writeText(
                """{
  "name": "aethershell-workspace",
  "version": "1.0.0",
  "runtime": "android-posix-v8",
  "features": ["sh", "su-root", "node-v8", "sqlite3", "curl", "httpd"]
}
"""
            )
        }

        val demoSql = File(homeDir, "demo.sql")
        if (!demoSql.exists()) {
            demoSql.writeText(
                """CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY, name TEXT, role TEXT);
DELETE FROM users;
INSERT INTO users (name, role) VALUES ('AetherAdmin', 'root'), ('TermuxBridge', 'shell'), ('GlassNode', 'vps');
SELECT id, name, role FROM users;
"""
            )
        }
    }
}
