package com.tftcompanion.overlay.core.util

/**
 * Bộ parser JSON thuần Kotlin siêu nhẹ (không phụ thuộc Android org.json hay thư viện ngoài).
 * Giúp đọc trực tiếp tft_static.min.json & tft_meta_brain.json trên cả Android lẫn JVM unit test.
 */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val value = p.readValue()
        return value
    }

    @Suppress("UNCHECKED_CAST")
    fun asMap(v: Any?): Map<String, Any?> = v as? Map<String, Any?> ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    fun asList(v: Any?): List<Any?> = v as? List<Any?> ?: emptyList()

    fun asString(v: Any?, default: String = ""): String = when (v) {
        is String -> v
        null -> default
        else -> v.toString()
    }

    fun asInt(v: Any?, default: Int = 0): Int = when (v) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }

    fun asDouble(v: Any?, default: Double = 0.0): Double = when (v) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: default
        else -> default
    }

    fun asBoolean(v: Any?, default: Boolean = false): Boolean = when (v) {
        is Boolean -> v
        is String -> v.equals("true", ignoreCase = true)
        else -> default
    }

    private class Parser(private val s: String) {
        private var i = 0
        private val n = s.length

        fun skipWs() {
            while (i < n) {
                when (s[i]) {
                    ' ', '\t', '\r', '\n' -> i++
                    else -> return
                }
            }
        }

        fun readValue(): Any? {
            skipWs()
            if (i >= n) return null
            return when (s[i]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> {
                    i += 4
                    true
                }
                'f' -> {
                    i += 5
                    false
                }
                'n' -> {
                    i += 4
                    null
                }
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            i++ // skip '{'
            skipWs()
            if (i < n && s[i] == '}') {
                i++
                return map
            }
            while (i < n) {
                skipWs()
                val key = readString()
                skipWs()
                if (i < n && s[i] == ':') i++
                val value = readValue()
                map[key] = value
                skipWs()
                if (i >= n) break
                val c = s[i++]
                if (c == '}') break
                // if ',', continue
            }
            return map
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            i++ // skip '['
            skipWs()
            if (i < n && s[i] == ']') {
                i++
                return list
            }
            while (i < n) {
                val value = readValue()
                list.add(value)
                skipWs()
                if (i >= n) break
                val c = s[i++]
                if (c == ']') break
            }
            return list
        }

        private fun readString(): String {
            if (i >= n || s[i] != '"') throw IllegalArgumentException("Expected '\"' at $i")
            i++
            val sb = StringBuilder()
            while (i < n) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\' && i < n) {
                    when (val esc = s[i++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 <= n) {
                                val code = s.substring(i, i + 4).toInt(16)
                                sb.append(code.toChar())
                                i += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = i
            var isFloat = false
            if (i < n && s[i] == '-') i++
            while (i < n) {
                val c = s[i]
                if (c in '0'..'9') {
                    i++
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    isFloat = true
                    i++
                } else {
                    break
                }
            }
            val token = s.substring(start, i)
            return if (isFloat) {
                token.toDouble()
            } else {
                token.toLongOrNull()?.let { if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it } ?: token.toDouble()
            }
        }
    }
}
