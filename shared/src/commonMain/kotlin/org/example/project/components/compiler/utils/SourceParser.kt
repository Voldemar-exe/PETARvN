package org.example.project.components.compiler.utils

import org.example.project.components.compiler.model.CompileError
import org.example.project.components.compiler.model.CompileException
import org.example.project.components.compiler.model.program.CodeItem
import org.example.project.components.compiler.model.program.DataDirective
import org.example.project.components.compiler.model.program.DataItem
import org.example.project.components.compiler.model.program.DataValue
import org.example.project.components.compiler.model.program.ParsedProgram
import org.example.project.components.compiler.model.program.Section
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.OpcodeKind
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register

class SourceParser {

    fun parse(lines: List<String>): ParsedProgram {
        val program = ParsedProgram()
        var section = Section.TEXT
        for ((index, rawLine) in lines.withIndex()) {
            val line = index + 1
            var text = AssemblyLexer.stripComment(rawLine).trim()
            if (text.isEmpty()) continue
            text = readLabels(text, program, section, line)
            if (text.isEmpty()) continue
            val (head, rest) = AssemblyLexer.splitHead(text)
            when {
                head.startsWith("%") -> readInclude(head, rest, line)
                head.equals("section", ignoreCase = true) -> section = readSection(rest, line)
                head.equals("global", ignoreCase = true) -> readGlobal(rest, line)
                else -> {
                    val directive = DataDirective.byMnemonic(head)
                    if (directive != null) readData(program, directive, rest, section, line)
                    else readInstruction(program, head, rest, section, line)
                }
            }
        }
        return program
    }

    private fun readLabels(
        text: String,
        program: ParsedProgram,
        section: Section,
        line: Int
    ): String {
        var rest = text
        while (true) {
            val withColon = AssemblyLexer.LABEL_WITH_COLON.find(rest)
            if (withColon != null) {
                defineLabel(program, withColon.groupValues[1], section, line)
                rest = rest.substring(withColon.range.last + 1).trim()
                if (rest.isEmpty()) return ""
                continue
            }
            val (head, tail) = AssemblyLexer.splitHead(rest)
            if (isImplicitLabel(head, tail)) {
                defineLabel(program, head, section, line)
                rest = tail
                if (rest.isEmpty()) return ""
                continue
            }
            return rest
        }
    }

    private fun isImplicitLabel(head: String, tail: String): Boolean {
        if (!AssemblyLexer.isIdentifier(head) || isKeyword(head)) return false
        if (tail.isEmpty()) return true
        val (next, _) = AssemblyLexer.splitHead(tail)
        return DataDirective.byMnemonic(next) != null || Opcode.byMnemonic(next) != null
    }

    private fun isKeyword(word: String): Boolean =
        Opcode.byMnemonic(word) != null ||
                DataDirective.byMnemonic(word) != null ||
                word.equals("section", ignoreCase = true) ||
                word.equals("global", ignoreCase = true) ||
                word.startsWith("%")

    private fun defineLabel(program: ParsedProgram, name: String, section: Section, line: Int) {
        if (Register.byName(name) != null || isKeyword(name) || name.lowercase() in RESERVED_WORDS)
            throw CompileException(
                line, CompileError.LABEL_OR_INSTRUCTION_EXPECTED,
                "name '$name' is prohibited"
            )
        if (program.hasSymbol(name))
            throw CompileException(line, CompileError.SYMBOL_REDEFINED, "symbol `$name' redefined")
        if (section == Section.TEXT) program.codeSymbols[name] = program.codeBytes
        else program.dataSymbols[name] = program.dataBytes
    }

    private fun readInclude(head: String, rest: String, line: Int) {
        if (!head.equals("%include", ignoreCase = true) || !AssemblyLexer.isQuotedFileName(rest))
            throw CompileException(
                line,
                CompileError.UNRECOGNISED_DIRECTIVE,
                "expected %include \"file_name\""
            )
    }

    private fun readSection(rest: String, line: Int): Section =
        Section.byToken(rest) ?: throw CompileException(
            line, CompileError.UNRECOGNISED_DIRECTIVE,
            "unsupported section '$rest' "
        )

    private fun readGlobal(rest: String, line: Int) {
        if (!AssemblyLexer.isIdentifier(rest))
            throw CompileException(
                line,
                CompileError.UNRECOGNISED_DIRECTIVE,
                "global awaits for label"
            )
    }

    private fun readData(
        program: ParsedProgram,
        directive: DataDirective,
        rest: String,
        section: Section,
        line: Int
    ) {
        if (section != Section.DATA)
            throw CompileException(
                line,
                CompileError.INVALID_SECTION,
                "data in .data"
            )
        if (rest.isEmpty())
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "${directive.name.lowercase()} needs at least one value"
            )
        val values =
            AssemblyLexer.splitOperands(rest, line).map { readDataValue(it, directive, line) }
        val item = DataItem(line, directive, values, program.dataBytes)
        program.dataLines[item.offset] = line
        program.data.add(item)
    }

    private fun readDataValue(token: String, directive: DataDirective, line: Int): DataValue {
        if (token.startsWith("'") || token.startsWith("\"")) {
            val quote = token[0]
            val content = AssemblyLexer.quotedContent(token, quote, line)
            if (content.any { it.code > 255 })
                throw CompileException(
                    line, CompileError.INVALID_CONSTANT,
                    "1 byte symbols only (code <= 255)"
                )
            if (quote == '"') {
                if (directive != DataDirective.DB)
                    throw CompileException(
                        line, CompileError.INVALID_OPERAND_COMBINATION,
                        "string uses only db"
                    )
                return DataValue.Bytes(content.map { it.code })
            }
            if (content.isEmpty())
                throw CompileException(
                    line,
                    CompileError.INVALID_CONSTANT,
                    "empty symbol"
                )
            if (directive == DataDirective.DB) return DataValue.Bytes(content.map { it.code })
            if (content.length > directive.bytes)
                throw CompileException(
                    line, CompileError.INVALID_CONSTANT,
                    "${directive.name.lowercase()} can be fit with ${directive.bytes}"
                )
            var packed = 0L
            for ((index, char) in content.withIndex()) packed =
                packed or (char.code.toLong() shl (8 * index))
            return DataValue.Num(packed)
        }
        val number = AssemblyLexer.numberOrNull(token, line)
        if (number != null) {
            if (number < directive.minValue || number > directive.maxValue)
                throw CompileException(
                    line, CompileError.VALUE_OUT_OF_RANGE,
                    "$number doesn't fit ${directive.name.lowercase()} (${directive.minValue}..${directive.maxValue})"
                )
            return DataValue.Num(number)
        }
        if (AssemblyLexer.isIdentifier(token)) return DataValue.Ref(token)
        throw CompileException(line, CompileError.INVALID_CONSTANT, "unknown '$token'")
    }

    private fun readInstruction(
        program: ParsedProgram,
        head: String,
        rest: String,
        section: Section,
        line: Int
    ) {
        val opcode = Opcode.byMnemonic(head)
            ?: throw CompileException(
                line, CompileError.PARSER_INSTRUCTION_EXPECTED,
                "parser: instruction expected'$head'"
            )
        if (section != Section.TEXT)
            throw CompileException(
                line,
                CompileError.INVALID_SECTION,
                "instructions in .text"
            )
        val tokens = if (rest.isEmpty()) emptyList() else AssemblyLexer.splitOperands(rest, line)
        val kind = opcode.kind
        var explicitSize = OperandSize.NONE
        var operandTokens = tokens
        if (kind.hasSizeArgument) {
            if (tokens.size != 2)
                throw CompileException(
                    line, CompileError.INVALID_OPERAND_COMBINATION,
                    "${opcode.name} expected: size (1, 2 or 4) and operand"
                )
            explicitSize = when (tokens[0].toLongOrNull()) {
                1L -> OperandSize.BYTE
                2L -> OperandSize.WORD
                4L -> OperandSize.DWORD
                else -> throw CompileException(
                    line, CompileError.OPERATION_SIZE_NOT_SPECIFIED,
                    "size must be 1, 2 or 4 received '${tokens[0]}'"
                )
            }
            operandTokens = listOf(tokens[1])
        } else if (kind.isByteOnly) {
            explicitSize = OperandSize.BYTE
        }
        if (operandTokens.size != opcode.arity)
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "${opcode.name} expect operands ${opcode.arity}, receive: ${operandTokens.size}"
            )
        val operands = operandTokens.map { readOperand(it, opcode, line) }
        program.codeLines[program.codeBytes] = line
        program.code.add(
            CodeItem(
                line,
                opcode,
                explicitSize,
                operands.getOrNull(0),
                operands.getOrNull(1)
            )
        )
    }

    private fun readOperand(token: String, opcode: Opcode, line: Int): Operand {
        if (token.startsWith("[")) {
            if (opcode.kind == OpcodeKind.JUMP)
                throw CompileException(
                    line, CompileError.INVALID_OPERAND_COMBINATION,
                    "Jump by address unsupported"
                )
            if (!token.endsWith("]"))
                throw CompileException(
                    line,
                    CompileError.INVALID_EFFECTIVE_ADDRESS,
                    "opened ( '$token'"
                )
            val inner = token.substring(1, token.length - 1).trim()
            if (inner.isEmpty() || inner.any { it in "+-*" } || inner.any { it.isWhitespace() })
                throw CompileException(
                    line, CompileError.INVALID_EFFECTIVE_ADDRESS,
                    "support [register], [label] or [num]"
                )
            if (inner.lowercase() in UNSUPPORTED_REGISTERS)
                throw CompileException(
                    line, CompileError.INVALID_EFFECTIVE_ADDRESS,
                    "register '$inner' can't store address"
                )
            val register = Register.byName(inner)
            if (register != null) {
                if (register.width != OperandSize.DWORD)
                    throw CompileException(
                        line, CompileError.INVALID_EFFECTIVE_ADDRESS,
                        "address can be stored only in 32-bit '$inner'"
                    )
                return Operand.Indirect(register)
            }
            val number = AssemblyLexer.numberOrNull(inner, line)
            if (number != null) return Operand.Direct(intValue(number, line))
            if (AssemblyLexer.isIdentifier(inner)) return Operand.Label(inner, inBrackets = true)
            throw CompileException(
                line,
                CompileError.INVALID_EFFECTIVE_ADDRESS,
                "unknown address'$inner'"
            )
        }
        if (token.startsWith("'")) {
            val content = AssemblyLexer.quotedContent(token, '\'', line)
            if (content.length != 1 || content[0].code > 255)
                throw CompileException(
                    line, CompileError.INVALID_CONSTANT,
                    "command support one byte symbol"
                )
            return Operand.Imm(content[0].code)
        }
        if (token.startsWith("\""))
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "string cannot be operand"
            )
        val register = Register.byName(token)
        if (register != null) return Operand.Reg(register)
        if (token.lowercase() in UNSUPPORTED_REGISTERS)
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "register '$token' doesn't work as operand"
            )
        val number = AssemblyLexer.numberOrNull(token, line)
        if (number != null) return Operand.Imm(intValue(number, line))
        if (AssemblyLexer.isIdentifier(token)) return Operand.Label(token, inBrackets = false)
        throw CompileException(
            line,
            CompileError.INVALID_OPERAND_COMBINATION,
            "unknown operand '$token'"
        )
    }

    private fun intValue(value: Long, line: Int): Int {
        if (value < Int.MIN_VALUE || value > Int.MAX_VALUE)
            throw CompileException(
                line, CompileError.VALUE_OUT_OF_RANGE,
                "$value doesn't fit in instruction"
            )
        return value.toInt()
    }

    companion object {
        private val UNSUPPORTED_REGISTERS =
            setOf("eip", "eflags", "cs", "ds", "ss", "es", "fs", "gs")
        private val RESERVED_WORDS = setOf("section", "global")
    }
}