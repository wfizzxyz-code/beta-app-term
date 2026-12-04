package com.example.engine

import kotlin.math.pow

/**
 * Lightweight on-device Python-syntax script evaluator (PyLite) supporting
 * variables, arithmetic (** , *, /, //, %, +, -), string literals, lists,
 * for-range loops, and print().
 */
class PyLiteEngine {

    fun execute(source: String): Result<List<String>> = runCatching {
        val output = mutableListOf<String>()
        val env = mutableMapOf<String, Any?>()
        val lines = source.lines()
        var idx = 0
        while (idx < lines.size) {
            val raw = lines[idx]
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) {
                idx++
                continue
            }
            if (line.startsWith("for ") && line.endsWith(":")) {
                val header = line.removePrefix("for ").removeSuffix(":").trim()
                val parts = header.split(" in ", limit = 2)
                if (parts.size != 2) error("Invalid for loop syntax: $line")
                val varName = parts[0].trim()
                val rangeExpr = parts[1].trim()
                val items = evalIterable(rangeExpr, env)
                val body = mutableListOf<String>()
                var j = idx + 1
                while (j < lines.size && (lines[j].startsWith("    ") || lines[j].startsWith("\t") || lines[j].isBlank())) {
                    if (lines[j].isNotBlank()) body.add(lines[j].trim())
                    j++
                }
                for (item in items) {
                    env[varName] = item
                    for (b in body) {
                        execStatement(b, env, output)
                    }
                }
                idx = j
                continue
            }
            execStatement(line, env, output)
            idx++
        }
        output
    }

    private fun execStatement(line: String, env: MutableMap<String, Any?>, output: MutableList<String>) {
        if (line.startsWith("print(") && line.endsWith(")")) {
            val inner = line.removePrefix("print(").removeSuffix(")")
            val args = splitTopLevelArgs(inner)
            val rendered = args.joinToString(" ") { formatValue(evalExpr(it.trim(), env)) }
            output.add(rendered)
            return
        }
        val eqIdx = findAssignmentEquals(line)
        if (eqIdx > 0) {
            val name = line.substring(0, eqIdx).trim()
            val expr = line.substring(eqIdx + 1).trim()
            env[name] = evalExpr(expr, env)
            return
        }
        val res = evalExpr(line, env)
        if (res != null) {
            output.add(formatValue(res))
        }
    }

    private fun findAssignmentEquals(line: String): Int {
        var inQuote: Char? = null
        for (i in line.indices) {
            val c = line[i]
            if (c == '\'' || c == '"') {
                inQuote = if (inQuote == c) null else if (inQuote == null) c else inQuote
            } else if (inQuote == null && c == '=') {
                val prev = line.getOrNull(i - 1)
                val next = line.getOrNull(i + 1)
                if (prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                    return i
                }
            }
        }
        return -1
    }

    private fun evalIterable(expr: String, env: Map<String, Any?>): List<Any?> {
        if (expr.startsWith("range(") && expr.endsWith(")")) {
            val args = splitTopLevelArgs(expr.removePrefix("range(").removeSuffix(")"))
                .map { (evalExpr(it.trim(), env) as? Number)?.toInt() ?: 0 }
            return when (args.size) {
                1 -> (0 until args[0]).toList()
                2 -> (args[0] until args[1]).toList()
                3 -> (args[0] until args[1] step args[2]).toList()
                else -> emptyList()
            }
        }
        val v = evalExpr(expr, env)
        if (v is List<*>) return v
        return emptyList()
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val args = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        var quote: Char? = null
        for (c in input) {
            if (c == '\'' || c == '"') {
                quote = if (quote == c) null else if (quote == null) c else quote
            } else if (quote == null) {
                when (c) {
                    '(', '[' -> depth++
                    ')', ']' -> depth--
                    ',' -> if (depth == 0) {
                        args.add(sb.toString())
                        sb.clear()
                        continue
                    }
                }
            }
            sb.append(c)
        }
        if (sb.isNotEmpty()) args.add(sb.toString())
        return args
    }

    private fun evalExpr(raw: String, env: Map<String, Any?>): Any? {
        val expr = raw.trim()
        if (expr.isEmpty()) return null
        if ((expr.startsWith("'") && expr.endsWith("'")) || (expr.startsWith("\"") && expr.endsWith("\""))) {
            return expr.substring(1, expr.length - 1)
        }
        if (expr.startsWith("[") && expr.endsWith("]")) {
            val inner = expr.substring(1, expr.length - 1)
            return splitTopLevelArgs(inner).map { evalExpr(it, env) }
        }
        if (expr == "True") return true
        if (expr == "False") return false
        if (expr == "None") return null
        if (env.containsKey(expr)) return env[expr]

        // len(...)
        if (expr.startsWith("len(") && expr.endsWith(")")) {
            val inner = evalExpr(expr.removePrefix("len(").removeSuffix(")"), env)
            return when (inner) {
                is String -> inner.length
                is List<*> -> inner.size
                else -> 0
            }
        }

        // Binary ops by precedence (+,- then *,/,//,% then **)
        val addSplit = findTopLevelOp(expr, listOf("+", "-"))
        if (addSplit != null) {
            val left = evalExpr(expr.substring(0, addSplit.first), env)
            val right = evalExpr(expr.substring(addSplit.first + addSplit.second.length), env)
            return if (addSplit.second == "+") {
                if (left is String || right is String) "${formatValue(left)}${formatValue(right)}"
                else addNums(left, right)
            } else {
                subNums(left, right)
            }
        }

        val mulSplit = findTopLevelOp(expr, listOf("//", "*", "/", "%"))
        if (mulSplit != null) {
            val left = evalExpr(expr.substring(0, mulSplit.first), env)
            val right = evalExpr(expr.substring(mulSplit.first + mulSplit.second.length), env)
            return when (mulSplit.second) {
                "*" -> if (left is String && right is Number) left.repeat(right.toInt().coerceAtLeast(0)) else mulNums(left, right)
                "/" -> divNums(left, right)
                "//" -> floorDivNums(left, right)
                "%" -> modNums(left, right)
                else -> null
            }
        }

        val powSplit = findTopLevelOp(expr, listOf("**"))
        if (powSplit != null) {
            val left = evalExpr(expr.substring(0, powSplit.first), env) as? Number ?: 0
            val right = evalExpr(expr.substring(powSplit.first + 2), env) as? Number ?: 0
            val res = left.toDouble().pow(right.toDouble())
            return if (res % 1.0 == 0.0 && res <= Long.MAX_VALUE) res.toLong() else res
        }

        if (expr.startsWith("(") && expr.endsWith(")")) {
            return evalExpr(expr.substring(1, expr.length - 1), env)
        }

        return expr.toLongOrNull() ?: expr.toDoubleOrNull() ?: error("Unsupported PyLite symbol: $expr")
    }

    private fun findTopLevelOp(expr: String, ops: List<String>): Pair<Int, String>? {
        var depth = 0
        var quote: Char? = null
        // Scan right-to-left for left-associativity
        var i = expr.length - 1
        while (i >= 0) {
            val c = expr[i]
            if (c == '\'' || c == '"') {
                quote = if (quote == c) null else if (quote == null) c else quote
            } else if (quote == null) {
                when (c) {
                    ')', ']' -> depth++
                    '(', '[' -> depth--
                }
                if (depth == 0) {
                    for (op in ops) {
                        if (i - op.length + 1 >= 0 && expr.substring(i - op.length + 1, i + 1) == op) {
                            val start = i - op.length + 1
                            // Avoid catching '**' as '*'
                            if (op == "*" && (expr.getOrNull(start - 1) == '*' || expr.getOrNull(i + 1) == '*')) continue
                            if (op == "/" && (expr.getOrNull(start - 1) == '/' || expr.getOrNull(i + 1) == '/')) continue
                            if (start > 0) return start to op
                        }
                    }
                }
            }
            i--
        }
        return null
    }

    private fun addNums(a: Any?, b: Any?): Number {
        val na = a as? Number ?: 0
        val nb = b as? Number ?: 0
        return if (na is Double || nb is Double) na.toDouble() + nb.toDouble() else na.toLong() + nb.toLong()
    }

    private fun subNums(a: Any?, b: Any?): Number {
        val na = a as? Number ?: 0
        val nb = b as? Number ?: 0
        return if (na is Double || nb is Double) na.toDouble() - nb.toDouble() else na.toLong() - nb.toLong()
    }

    private fun mulNums(a: Any?, b: Any?): Number {
        val na = a as? Number ?: 0
        val nb = b as? Number ?: 0
        return if (na is Double || nb is Double) na.toDouble() * nb.toDouble() else na.toLong() * nb.toLong()
    }

    private fun divNums(a: Any?, b: Any?): Number {
        val na = (a as? Number)?.toDouble() ?: 0.0
        val nb = (b as? Number)?.toDouble() ?: 1.0
        return na / nb
    }

    private fun floorDivNums(a: Any?, b: Any?): Long {
        val na = (a as? Number)?.toLong() ?: 0L
        val nb = (b as? Number)?.toLong() ?: 1L
        return na / nb
    }

    private fun modNums(a: Any?, b: Any?): Long {
        val na = (a as? Number)?.toLong() ?: 0L
        val nb = (b as? Number)?.toLong() ?: 1L
        return na % nb
    }

    private fun formatValue(v: Any?): String = when (v) {
        null -> "None"
        is List<*> -> "[${v.joinToString(", ") { formatValue(it) }}]"
        else -> v.toString()
    }
}
