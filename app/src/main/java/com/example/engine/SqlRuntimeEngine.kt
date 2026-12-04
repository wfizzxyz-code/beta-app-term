package com.example.engine

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SqlRuntimeEngine {

    suspend fun execute(dbFile: File, sqlInput: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            dbFile.parentFile?.mkdirs()
            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            val output = mutableListOf<String>()
            db.use { database ->
                val trimmed = sqlInput.trim()
                if (trimmed == ".tables") {
                    val cursor = database.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;",
                        null
                    )
                    cursor.use {
                        val names = mutableListOf<String>()
                        while (it.moveToNext()) names.add(it.getString(0))
                        output.add(if (names.isEmpty()) "(no tables)" else names.joinToString("  "))
                    }
                    return@runCatching output
                }
                if (trimmed == ".schema") {
                    val cursor = database.rawQuery(
                        "SELECT sql FROM sqlite_master WHERE sql IS NOT NULL;",
                        null
                    )
                    cursor.use {
                        while (it.moveToNext()) {
                            output.add(it.getString(0) + ";")
                        }
                    }
                    if (output.isEmpty()) output.add("(empty schema)")
                    return@runCatching output
                }

                val statements = splitSqlStatements(trimmed)
                for (stmt in statements) {
                    val clean = stmt.trim()
                    if (clean.isEmpty()) continue
                    val upper = clean.uppercase()
                    if (upper.startsWith("SELECT") || upper.startsWith("PRAGMA") || upper.startsWith("EXPLAIN") || upper.startsWith("WITH")) {
                        val cursor = database.rawQuery(clean, null)
                        cursor.use { c ->
                            val cols = c.columnNames
                            if (cols.isNotEmpty()) {
                                output.add(cols.joinToString(" | "))
                                output.add(cols.joinToString("-+-") { "-".repeat(it.length.coerceAtLeast(3)) })
                            }
                            var count = 0
                            while (c.moveToNext()) {
                                val row = (0 until c.columnCount).joinToString(" | ") { idx ->
                                    c.getString(idx) ?: "NULL"
                                }
                                output.add(row)
                                count++
                            }
                            output.add("($count row${if (count == 1) "" else "s"})")
                        }
                    } else {
                        database.execSQL(clean)
                        output.add("OK: ${clean.take(64)}")
                    }
                }
            }
            output
        }
    }

    private fun splitSqlStatements(sql: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inSingleQuote = false
        for (ch in sql) {
            if (ch == '\'') inSingleQuote = !inSingleQuote
            if (ch == ';' && !inSingleQuote) {
                result.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (current.isNotBlank()) result.add(current.toString())
        return result
    }
}
