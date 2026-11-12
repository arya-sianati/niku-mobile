package com.niku.app.util

/**
 * Pure-Kotlin RFC 8259 JSON parser & writer so persistence serialization executes
 * identically in JVM JUnit tests and Android API 24–34 without Android org.json stubs.
 */
sealed class JsonValue {
    abstract fun toJsonString(): String
}

data class JsonObject(val fields: Map<String, JsonValue>) : JsonValue() {
    override fun toJsonString(): String {
        val sb = StringBuilder("{")
        var first = true
        for ((key, value) in fields) {
            if (!first) sb.append(',')
            first = false
            sb.append(JsonCodec.escapeString(key))
            sb.append(':')
            sb.append(value.toJsonString())
        }
        sb.append('}')
        return sb.toString()
    }

    fun stringOrNull(key: String): String? = (fields[key] as? JsonString)?.value
    fun boolOrNull(key: String): Boolean? = (fields[key] as? JsonBool)?.value
    fun intOrNull(key: String): Int? = (fields[key] as? JsonNumber)?.value?.toInt()
    fun longOrNull(key: String): Long? = (fields[key] as? JsonNumber)?.value?.toLong()
    fun doubleOrNull(key: String): Double? = (fields[key] as? JsonNumber)?.value
    fun objectOrNull(key: String): JsonObject? = fields[key] as? JsonObject
    fun arrayOrNull(key: String): JsonArray? = fields[key] as? JsonArray
}

data class JsonArray(val items: List<JsonValue>) : JsonValue() {
    override fun toJsonString(): String {
        val sb = StringBuilder("[")
        items.forEachIndexed { idx, value ->
            if (idx > 0) sb.append(',')
            sb.append(value.toJsonString())
        }
        sb.append(']')
        return sb.toString()
    }
}

data class JsonString(val value: String) : JsonValue() {
    override fun toJsonString(): String = JsonCodec.escapeString(value)
}

data class JsonNumber(val value: Double, val raw: String? = null) : JsonValue() {
    constructor(value: Long) : this(value.toDouble(), value.toString())
    constructor(value: Int) : this(value.toDouble(), value.toString())

    override fun toJsonString(): String {
        if (raw != null) return raw
        val asLong = value.toLong()
        return if (asLong.toDouble() == value) asLong.toString() else value.toString()
    }
}

data class JsonBool(val value: Boolean) : JsonValue() {
    override fun toJsonString(): String = if (value) "true" else "false"
}

data object JsonNull : JsonValue() {
    override fun toJsonString(): String = "null"
}

object JsonCodec {

    fun parse(input: String): JsonValue {
        val parser = Parser(input)
        val result = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing JSON content at index ${parser.index}")
        }
        return result
    }

    fun parseObjectOrNull(input: String?): JsonObject? {
        if (input.isNullOrBlank()) return null
        return try {
            parse(input) as? JsonObject
        } catch (_: Exception) {
            null
        }
    }

    fun escapeString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class Parser(private val src: String) {
        var index: Int = 0

        fun isAtEnd(): Boolean = index >= src.length

        fun skipWhitespace() {
            while (!isAtEnd() && src[index].isWhitespace()) {
                index++
            }
        }

        fun parseValue(): JsonValue {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val c = src[index]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonString(parseString())
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$c' at index $index")
            }
        }

        private fun parseObject(): JsonObject {
            expect('{')
            skipWhitespace()
            val map = linkedMapOf<String, JsonValue>()
            if (peek('}')) {
                index++
                return JsonObject(map)
            }
            while (true) {
                skipWhitespace()
                if (!peek('"')) throw IllegalArgumentException("Expected object key at $index")
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (peek(',')) {
                    index++
                } else if (peek('}')) {
                    index++
                    break
                } else {
                    throw IllegalArgumentException("Expected ',' or '}' in object at $index")
                }
            }
            return JsonObject(map)
        }

        private fun parseArray(): JsonArray {
            expect('[')
            skipWhitespace()
            val items = mutableListOf<JsonValue>()
            if (peek(']')) {
                index++
                return JsonArray(items)
            }
            while (true) {
                items.add(parseValue())
                skipWhitespace()
                if (peek(',')) {
                    index++
                } else if (peek(']')) {
                    index++
                    break
                } else {
                    throw IllegalArgumentException("Expected ',' or ']' in array at $index")
                }
            }
            return JsonArray(items)
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (!isAtEnd()) {
                val ch = src[index++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (isAtEnd()) throw IllegalArgumentException("Unterminated escape sequence")
                        when (val esc = src[index++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (index + 4 > src.length) {
                                    throw IllegalArgumentException("Invalid unicode escape at $index")
                                }
                                val hex = src.substring(index, index + 4)
                                index += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc' at $index")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseBoolean(): JsonBool {
            return if (src.startsWith("true", index)) {
                index += 4
                JsonBool(true)
            } else if (src.startsWith("false", index)) {
                index += 5
                JsonBool(false)
            } else {
                throw IllegalArgumentException("Invalid boolean literal at $index")
            }
        }

        private fun parseNull(): JsonNull {
            if (src.startsWith("null", index)) {
                index += 4
                return JsonNull
            }
            throw IllegalArgumentException("Invalid null literal at $index")
        }

        private fun parseNumber(): JsonNumber {
            val start = index
            if (src[index] == '-') index++
            while (!isAtEnd() && src[index] in '0'..'9') index++
            if (!isAtEnd() && src[index] == '.') {
                index++
                if (isAtEnd() || src[index] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid decimal at $index")
                }
                while (!isAtEnd() && src[index] in '0'..'9') index++
            }
            if (!isAtEnd() && (src[index] == 'e' || src[index] == 'E')) {
                index++
                if (!isAtEnd() && (src[index] == '+' || src[index] == '-')) index++
                if (isAtEnd() || src[index] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at $index")
                }
                while (!isAtEnd() && src[index] in '0'..'9') index++
            }
            val raw = src.substring(start, index)
            val parsed = raw.toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number '$raw' at $start")
            return JsonNumber(parsed, raw)
        }

        private fun peek(expected: Char): Boolean = !isAtEnd() && src[index] == expected

        private fun expect(expected: Char) {
            if (isAtEnd() || src[index] != expected) {
                throw IllegalArgumentException("Expected '$expected' at index $index")
            }
            index++
        }
    }
}
