package org.example.project.components.compiler.utils

import org.example.project.components.compiler.model.CompileError
import org.example.project.components.compiler.model.CompileException

object AssemblyLexer {

    val LABEL_WITH_COLON = Regex("^([A-Za-z._][A-Za-z0-9._]*):\\s*")
    private val IDENTIFIER = Regex("[A-Za-z._][A-Za-z0-9._]*")
    private val WHITESPACE = Regex("\\s+")
    private val QUOTED_FILE_NAME = Regex("\"[^\"]*\"")

    fun isIdentifier(text: String): Boolean = IDENTIFIER.matches(text)

    fun isQuotedFileName(text: String): Boolean = QUOTED_FILE_NAME.matches(text)

    fun splitHead(text: String): Pair<String, String> {
        val parts = text.split(WHITESPACE, limit = 2)
        return parts[0] to (if (parts.size > 1) parts[1].trim() else "")
    }

    fun stripComment(line: String): String {
        var quote: Char? = null
        for ((index, char) in line.withIndex()) {
            when {
                quote != null -> if (char == quote) quote = null
                char == '\'' || char == '"' -> quote = char
                char == ';' -> return line.substring(0, index)
            }
        }
        return line
    }

    fun splitOperands(text: String, line: Int): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        var quote: Char? = null
        for (char in text) {
            when {
                quote != null -> { current.append(char); if (char == quote) quote = null }
                char == '\'' || char == '"' -> { quote = char; current.append(char) }
                char == '[' -> { depth++; current.append(char) }
                char == ']' -> {
                    depth--
                    if (depth < 0) throw CompileException(line, CompileError.INVALID_EFFECTIVE_ADDRESS, "extra ']'")
                    current.append(char)
                }
                char == ',' && depth == 0 -> { result.add(current.toString().trim()); current.clear() }
                char.isWhitespace() && depth == 0 && current.isNotBlank() ->
                    throw CompileException(line, CompileError.COMMA_EXPECTED,
                        "comma or end of line expected: '$text'")
                else -> current.append(char)
            }
        }
        if (quote != null)
            throw CompileException(line, CompileError.INVALID_CONSTANT, "unclosed comma")
        if (depth != 0)
            throw CompileException(line, CompileError.INVALID_EFFECTIVE_ADDRESS, "unclosed '['")
        result.add(current.toString().trim())
        if (result.any { it.isEmpty() })
            throw CompileException(line, CompileError.COMMA_EXPECTED, "empty operand")
        return result
    }

    fun quotedContent(token: String, quote: Char, line: Int): String {
        if (token.length < 2 || token[token.length - 1] != quote)
            throw CompileException(line, CompileError.INVALID_CONSTANT, "unclosed comma '$token'")
        return token.substring(1, token.length - 1)
    }

    fun numberOrNull(token: String, line: Int): Long? {
        if (token.isEmpty()) return null
        val first = token[0]
        val looksNumeric = first.isDigit() ||
                ((first == '-' || first == '+') && token.length > 1 && token[1].isDigit())
        if (!looksNumeric) return null
        var text = token
        var negative = false
        if (first == '-' || first == '+') {
            negative = first == '-'
            text = text.substring(1)
        }
        val radix = when {
            text.startsWith("0x", ignoreCase = true) -> 16
            text.startsWith("0b", ignoreCase = true) -> 2
            else -> 10
        }
        if (radix != 10) text = text.substring(2)
        val value = text.toLongOrNull(radix)
            ?: throw CompileException(
                line,
                CompileError.INVALID_CONSTANT,
                "wrong const '$token'"
            )
        return if (negative) -value else value
    }
}