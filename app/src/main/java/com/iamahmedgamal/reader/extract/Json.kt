package com.iamahmedgamal.reader.extract

/**
 * Minimal JSON reader for the app's own bundled schema files (pron_dict.json today, rule files next).
 * Pure Kotlin, no Android and no org.json, so it is testable with the standalone compiler and cannot
 * behave differently between the sandbox and a device.
 *
 * Deliberately small: objects, arrays, strings (with \u escapes and surrogate pairs), numbers, true,
 * false, null. Malformed input returns null instead of throwing, so a bad asset degrades to "no
 * dictionary" rather than a crash at startup.
 */
object Json {

    sealed class Value {
        data class Str(val v: String) : Value()
        data class Num(val v: Double) : Value()
        data class Bool(val v: Boolean) : Value()
        object Null : Value()
        data class Arr(val items: List<Value>) : Value()
        data class Obj(val fields: Map<String, Value>) : Value()

        fun str(): String? = (this as? Str)?.v
        fun obj(): Map<String, Value>? = (this as? Obj)?.fields
        fun arr(): List<Value>? = (this as? Arr)?.items
    }

    fun parse(text: String): Value? {
        val p = Parser(text)
        val v = p.value() ?: return null
        p.ws()
        return if (p.i == text.length) v else null
    }

    private class Parser(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Value? {
            ws()
            if (i >= s.length) return null
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()?.let { Value.Str(it) }
                't' -> if (s.startsWith("true", i)) { i += 4; Value.Bool(true) } else null
                'f' -> if (s.startsWith("false", i)) { i += 5; Value.Bool(false) } else null
                'n' -> if (s.startsWith("null", i)) { i += 4; Value.Null } else null
                else -> if (c == '-' || c.isDigit()) num() else null
            }
        }
        fun obj(): Value? {
            i++ // {
            val m = LinkedHashMap<String, Value>()
            ws()
            if (i < s.length && s[i] == '}') { i++; return Value.Obj(m) }
            while (true) {
                ws()
                val k = str() ?: return null
                ws()
                if (i >= s.length || s[i] != ':') return null
                i++
                val v = value() ?: return null
                m[k] = v
                ws()
                if (i >= s.length) return null
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return Value.Obj(m) }
                    else -> return null
                }
            }
        }
        fun arr(): Value? {
            i++ // [
            val l = ArrayList<Value>()
            ws()
            if (i < s.length && s[i] == ']') { i++; return Value.Arr(l) }
            while (true) {
                val v = value() ?: return null
                l.add(v)
                ws()
                if (i >= s.length) return null
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return Value.Arr(l) }
                    else -> return null
                }
            }
        }
        fun str(): String? {
            if (i >= s.length || s[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (i >= s.length) return null
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) return null
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }
        fun num(): Value? {
            val start = i
            if (i < s.length && s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            return s.substring(start, i).toDoubleOrNull()?.let { Value.Num(it) }
        }
    }

    /**
     * Escapes a string for a JSON string literal. The request bodies are built by hand (no
     * serialization library in the app), so this is what keeps a quote or a newline in a paragraph
     * from producing a malformed body the Worker rejects.
     */
    fun escape(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        return sb.toString()
    }
}
