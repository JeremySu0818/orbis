package com.jeremysu0818.orbis.domain.io

/**
 * Tiny dependency-free JSON writer and recursive-descent parser used for the
 * backup/restore file format. Pure Kotlin, unit-testable on the JVM.
 *
 * Supported values: null, Boolean, Long, Double, String, List<Any?>,
 * Map<String, Any?>.
 */
object Json {

    class ParseException(message: String, val offset: Int) : Exception("$message (at $offset)")

    // ---------- Writing ----------

    fun escape(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\u000C' -> sb.append("\\f")
                '\u0008' -> sb.append("\\b")
                else -> {
                    if (c < ' ' || c == '\u007F') {
                        sb.append("\\u").append(c.code.toString(16).padStart(4, '0').lowercase())
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        return sb.toString()
    }

    fun write(value: Any?, sb: StringBuilder = StringBuilder()): String {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(value.toString())
            is Long -> sb.append(value.toString())
            is Int -> sb.append(value.toString())
            is Short -> sb.append(value.toString())
            is Byte -> sb.append(value.toString())
            is Double -> {
                if (value.isNaN() || value.isInfinite()) sb.append("null")
                else if (value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15) {
                    sb.append(value.toLong().toString())
                } else sb.append(value.toString())
            }
            is Float -> {
                val d = value.toDouble()
                if (d.isNaN() || d.isInfinite()) sb.append("null") else sb.append(d.toString())
            }
            is String -> {
                sb.append('"').append(escape(value)).append('"')
            }
            is Enum<*> -> sb.append('"').append(escape(value.name)).append('"')
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    sb.append('"').append(escape(k.toString())).append("\":")
                    write(v, sb)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (v in value) {
                    if (!first) sb.append(',')
                    first = false
                    write(v, sb)
                }
                sb.append(']')
            }
            is Array<*> -> write(value.asList(), sb)
            else -> throw IllegalArgumentException("Unsupported JSON value: ${value::class}")
        }
        return sb.toString()
    }

    // ---------- Parsing ----------

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWhitespace()
        val value = p.parseValue()
        p.skipWhitespace()
        if (!p.eof()) throw p.error("Unexpected trailing content")
        return value
    }

    @Suppress("UNCHECKED_CAST")
    fun parseObject(text: String): Map<String, Any?> = parse(text) as? Map<String, Any?>
        ?: throw ParseException("Root element is not an object", 0)

    private class Parser(private val text: String) {
        var pos = 0

        fun eof() = pos >= text.length

        fun error(msg: String) = ParseException(msg, pos)

        fun skipWhitespace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            if (eof()) throw error("Unexpected end of input")
            return when (val c = text[pos]) {
                '{' -> parseObjectBody()
                '[' -> parseArrayBody()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> {
                    if (c == '-' || c.isDigit()) parseNumber() else throw error("Unexpected character '$c'")
                }
            }
        }

        private fun parseLiteral(lit: String, value: Any?): Any? {
            if (!text.startsWith(lit, pos)) throw error("Invalid literal")
            pos += lit.length
            return value
        }

        private fun parseObjectBody(): Map<String, Any?> {
            pos++ // {
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!eof() && text[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (eof() || text[pos] != '"') throw error("Expected key")
                val key = parseString()
                skipWhitespace()
                if (eof() || text[pos] != ':') throw error("Expected ':'")
                pos++
                skipWhitespace()
                map[key] = parseValue()
                skipWhitespace()
                if (eof()) throw error("Unterminated object")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw error("Expected ',' or '}'")
                }
            }
        }

        private fun parseArrayBody(): List<Any?> {
            pos++ // [
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (!eof() && text[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                skipWhitespace()
                list.add(parseValue())
                skipWhitespace()
                if (eof()) throw error("Unterminated array")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw error("Expected ',' or ']'")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (eof()) throw error("Unterminated string")
                when (val c = text[pos++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (eof()) throw error("Unterminated escape")
                        when (val e = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\u0008')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) throw error("Bad unicode escape")
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw error("Bad unicode escape")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw error("Invalid escape '\\$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun parseNumber(): Any {
            val start = pos
            if (!eof() && text[pos] == '-') pos++
            while (!eof() && text[pos].isDigit()) pos++
            var isFloat = false
            if (!eof() && text[pos] == '.') {
                isFloat = true
                pos++
                while (!eof() && text[pos].isDigit()) pos++
            }
            if (!eof() && (text[pos] == 'e' || text[pos] == 'E')) {
                isFloat = true
                pos++
                if (!eof() && (text[pos] == '+' || text[pos] == '-')) pos++
                while (!eof() && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            return if (isFloat) {
                raw.toDouble() ?: throw error("Bad number '$raw'")
            } else {
                raw.toLongOrNull() ?: raw.toLong()
            }
        }
    }
}
