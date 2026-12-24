package dev.moh23rd.glassplayer.backup

/**
 * A small JSON reader and writer for Segment 18 backup files. Plain Kotlin
 * with no Android or network code, so it is unit tested on the JVM.
 *
 * It handles everything a backup needs: objects, arrays, strings with the
 * standard escapes, numbers, booleans and null. Duplicate keys, trailing
 * commas, leading zero numbers and text after the value are rejected.
 */
sealed interface JsonValue {
    data class Obj(val values: LinkedHashMap<String, JsonValue> = LinkedHashMap()) : JsonValue
    data class Arr(val values: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue

    /** A number kept as its JSON text, so whole numbers and decimals stay exact. */
    data class Num(val raw: String) : JsonValue {
        fun toLongOrNull(): Long? =
            if (raw.contains('.') || raw.contains('e') || raw.contains('E')) null else raw.toLongOrNull()

        fun toIntOrNull(): Int? =
            toLongOrNull()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

        fun toFloatOrNull(): Float? = raw.toFloatOrNull()?.takeIf { it.isFinite() }

        fun toDoubleOrNull(): Double? = raw.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    data class Bool(val value: Boolean) : JsonValue
    object Null : JsonValue
}

/** A backup file or a piece of one is not valid JSON. */
class JsonParseException(message: String) : Exception(message)

private const val MAX_JSON_DEPTH = 64

/** Reads one JSON value from [text]. A leading UTF-8 byte-order mark is ignored. */
fun parseJson(text: String): JsonValue {
    val clean = text.removePrefix("\uFEFF")
    val parser = JsonParser(clean)
    val value = parser.parseValue(0)
    parser.skipWhitespace()
    if (!parser.atEnd()) throw JsonParseException("Unexpected text after the JSON value")
    return value
}

/** Writes [value] as indented JSON text, so a plain backup stays easy to read. */
fun formatJson(value: JsonValue): String = buildString { writeJsonValue(value, 0, this) }

private class JsonParser(private val text: String) {
    private var index = 0

    fun atEnd(): Boolean = index >= text.length

    fun skipWhitespace() {
        while (index < text.length && text[index] in " \t\r\n") index++
    }

    fun parseValue(depth: Int): JsonValue {
        if (depth > MAX_JSON_DEPTH) throw JsonParseException("JSON is nested too deeply")
        skipWhitespace()
        if (atEnd()) throw JsonParseException("Unexpected end of JSON")
        return when (val ch = text[index]) {
            '{' -> parseObject(depth)
            '[' -> parseArray(depth)
            '"' -> JsonValue.Str(parseString())
            't' -> {
                expectLiteral("true")
                JsonValue.Bool(true)
            }
            'f' -> {
                expectLiteral("false")
                JsonValue.Bool(false)
            }
            'n' -> {
                expectLiteral("null")
                JsonValue.Null
            }
            else -> if (ch == '-' || ch in '0'..'9') parseNumber() else {
                throw JsonParseException("Unexpected character '$ch' at $index")
            }
        }
    }

    private fun parseObject(depth: Int): JsonValue.Obj {
        index++ // {
        val values = LinkedHashMap<String, JsonValue>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return JsonValue.Obj(values)
        }
        while (true) {
            skipWhitespace()
            if (peek() != '"') throw JsonParseException("Expected a key name at $index")
            val key = parseString()
            skipWhitespace()
            expectChar(':')
            val value = parseValue(depth + 1)
            if (values.containsKey(key)) throw JsonParseException("Duplicate key \"$key\"")
            values[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    break
                }
                else -> throw JsonParseException("Expected ',' or '}' at $index")
            }
        }
        return JsonValue.Obj(values)
    }

    private fun parseArray(depth: Int): JsonValue.Arr {
        index++ // [
        val values = ArrayList<JsonValue>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return JsonValue.Arr(values)
        }
        while (true) {
            values.add(parseValue(depth + 1))
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> {
                    index++
                    break
                }
                else -> throw JsonParseException("Expected ',' or ']' at $index")
            }
        }
        return JsonValue.Arr(values)
    }

    private fun parseString(): String {
        index++ // "
        val out = StringBuilder()
        while (true) {
            if (atEnd()) throw JsonParseException("Unclosed string")
            val ch = text[index++]
            when {
                ch == '"' -> return out.toString()
                ch == '\\' -> {
                    if (atEnd()) throw JsonParseException("Unclosed escape")
                    when (val esc = text[index++]) {
                        '"' -> out.append('"')
                        '\\' -> out.append('\\')
                        '/' -> out.append('/')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (index + 4 > text.length) throw JsonParseException("Short \\u escape")
                            val hex = text.substring(index, index + 4)
                            val code = hex.toIntOrNull(16) ?: throw JsonParseException("Bad \\u escape")
                            out.append(code.toChar())
                            index += 4
                        }
                        else -> throw JsonParseException("Bad escape \\$esc")
                    }
                }
                ch < ' ' -> throw JsonParseException("Control character in string")
                else -> out.append(ch)
            }
        }
    }

    private fun parseNumber(): JsonValue.Num {
        val start = index
        if (peek() == '-') index++
        if (atEnd()) throw JsonParseException("Bad number")
        if (peek() == '0') {
            index++
        } else if (peek() in '1'..'9') {
            while (!atEnd() && peek() in '0'..'9') index++
        } else {
            throw JsonParseException("Bad number")
        }
        if (!atEnd() && peek() == '.') {
            index++
            if (atEnd() || peek() !in '0'..'9') throw JsonParseException("Bad fraction")
            while (!atEnd() && peek() in '0'..'9') index++
        }
        if (!atEnd() && (peek() == 'e' || peek() == 'E')) {
            index++
            if (!atEnd() && (peek() == '+' || peek() == '-')) index++
            if (atEnd() || peek() !in '0'..'9') throw JsonParseException("Bad exponent")
            while (!atEnd() && peek() in '0'..'9') index++
        }
        return JsonValue.Num(text.substring(start, index))
    }

    private fun expectLiteral(literal: String) {
        if (!text.startsWith(literal, index)) throw JsonParseException("Bad literal at $index")
        index += literal.length
    }

    private fun expectChar(expected: Char) {
        if (atEnd() || text[index] != expected) throw JsonParseException("Expected '$expected' at $index")
        index++
    }

    private fun peek(): Char = if (atEnd()) '\u0000' else text[index]
}

private fun writeJsonValue(value: JsonValue, indent: Int, out: StringBuilder) {
    when (value) {
        is JsonValue.Obj -> {
            if (value.values.isEmpty()) {
                out.append("{}")
                return
            }
            out.append("{\n")
            val entries = value.values.entries.toList()
            entries.forEachIndexed { position, (key, child) ->
                out.append("  ".repeat(indent + 1))
                appendJsonString(key, out)
                out.append(": ")
                writeJsonValue(child, indent + 1, out)
                if (position < entries.size - 1) out.append(',')
                out.append('\n')
            }
            out.append("  ".repeat(indent)).append('}')
        }
        is JsonValue.Arr -> {
            if (value.values.isEmpty()) {
                out.append("[]")
                return
            }
            out.append("[\n")
            value.values.forEachIndexed { position, child ->
                out.append("  ".repeat(indent + 1))
                writeJsonValue(child, indent + 1, out)
                if (position < value.values.size - 1) out.append(',')
                out.append('\n')
            }
            out.append("  ".repeat(indent)).append(']')
        }
        is JsonValue.Str -> appendJsonString(value.value, out)
        is JsonValue.Num -> out.append(value.raw)
        is JsonValue.Bool -> out.append(if (value.value) "true" else "false")
        JsonValue.Null -> out.append("null")
    }
}

private fun appendJsonString(value: String, out: StringBuilder) {
    out.append('"')
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (ch < ' ') {
                out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                out.append(ch)
            }
        }
    }
    out.append('"')
}
