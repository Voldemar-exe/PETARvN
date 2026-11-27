package org.example.project.components.compiler.utils

import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.compiler.model.CompileError
import org.example.project.components.compiler.model.CompileException
import org.example.project.components.compiler.model.program.CodeItem
import org.example.project.components.compiler.model.program.DataItem
import org.example.project.components.compiler.model.program.DataValue
import org.example.project.components.compiler.model.program.ParsedProgram
import org.example.project.components.memory.Memory
import org.example.project.components.memory.MemoryMap
import org.example.project.components.translator.InstructionCodec
import org.example.project.components.translator.Translator
import org.example.project.components.translator.model.Instruction
import org.example.project.components.translator.model.instruction.AddressingMode
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.OpcodeKind
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register

class ProgramAssembler(private val codec: InstructionCodec) {

    fun assemble(
        program: ParsedProgram,
        memory: Memory,
        lineCount: Int
    ): CompilationResult.Success {
        val entryPoint = program.codeSymbols["main"]
            ?: throw CompileException(
                lineCount,
                CompileError.SYMBOL_UNDEFINED,
                "symbol `main' not defined"
            )
        val dataStart = 512
        val totalWords = program.code.size + program.dataBytes / Memory.WORD_BYTES
        if (totalWords > memory.sizeWords)
            throw CompileException(
                lineCount, CompileError.VALUE_OUT_OF_RANGE,
                "programm takes $totalWords words and memory — ${memory.sizeWords}"
            )
        val symbols = program.codeSymbols.toMutableMap()
        for ((name, offset) in program.dataSymbols) symbols[name] = dataStart + offset
        val sourceMap = program.codeLines.toMutableMap()
        for ((offset, line) in program.dataLines) sourceMap[dataStart + offset] = line
        val words = ArrayList<Int>(Memory.DEFAULT_SIZE_WORDS)
        for (item in program.code) words.add(assembleInstruction(item, symbols, memory))
        while (words.size < 512) words.add(0)
        for (item in program.data) packData(item, symbols, words)
        return CompilationResult.Success(
            words,
            entryPoint,
            symbols,
            sourceMap,
            program.code.size,
            dataStart
        )
    }

    private fun assembleInstruction(
        item: CodeItem,
        symbols: Map<String, Int>,
        memory: Memory
    ): Int {
        val asAddress = item.opcode.kind.takesAddress
        val dst = item.dst?.let { resolve(it, asAddress, item.line, symbols, memory) }
        val src = item.src?.let { resolve(it, false, item.line, symbols, memory) }
        checkCombination(item, dst, src)
        val size = inferSize(item, dst, src)
        val mode = modeFor(item.line, dst, src)
        return try {
            codec.encode(Instruction(item.opcode, size, mode, dst, src))
        } catch (e: IllegalArgumentException) {
            throw CompileException(
                item.line, CompileError.INVALID_OPERAND_COMBINATION,
                e.message ?: CompileError.INVALID_OPERAND_COMBINATION.defaultMessage
            )
        }
    }

    private fun checkCombination(item: CodeItem, dst: Operand?, src: Operand?) {
        val kind = item.opcode.kind
        val line = item.line
        if (dst is Operand.Imm && kind.writesResult)
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "num can't be a receiver"
            )
        if (dst.isMemory() && src.isMemory())
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "both operands in memory"
            )
        if (dst.isMemory() && src is Operand.Imm)
            throw CompileException(
                line, CompileError.OPERATION_SIZE_NOT_SPECIFIED,
                "operation size not specified"
            )
        if (kind.forbidsMemory && (dst.isMemory() || src.isMemory()))
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "works only with numbers and register"
            )
        if (kind == OpcodeKind.SHIFT) {
            val valid = (src is Operand.Imm && src.value in 0..31) ||
                    (src is Operand.Reg && src.register == Register.CL)
            if (!valid)
                throw CompileException(
                    line, CompileError.INVALID_OPERAND_COMBINATION,
                    "counter is 0..31 or register CL"
                )
        }
        if (item.opcode == Opcode.XCHG && src is Operand.Imm)
            throw CompileException(
                line,
                CompileError.INVALID_OPERAND_COMBINATION,
                "swap with num is prohibited"
            )
        if (item.opcode == Opcode.PRINT_STRING && dst !is Operand.Direct && dst !is Operand.Indirect)
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "PRINT_STRING awaits for address"
            )
        if (kind == OpcodeKind.JUMP && dst !is Operand.Direct)
            throw CompileException(
                line, CompileError.INVALID_OPERAND_COMBINATION,
                "Jump awaits for address"
            )
    }

    private fun inferSize(item: CodeItem, dst: Operand?, src: Operand?): OperandSize {
        if (item.explicitSize != OperandSize.NONE) {
            val register = (dst as? Operand.Reg)?.register ?: (src as? Operand.Reg)?.register
            if (register != null && register.width != item.explicitSize)
                throw CompileException(
                    item.line, CompileError.OPERAND_SIZE_MISMATCH,
                    "register ${register.name} size doesn't match ${item.explicitSize.bytes}"
                )
            return item.explicitSize
        }
        if (item.opcode.kind.isSizeless) return OperandSize.NONE
        val dstRegister = (dst as? Operand.Reg)?.register
        val srcRegister = (src as? Operand.Reg)?.register
        val size = dstRegister?.width ?: srcRegister?.width
        ?: throw CompileException(
            item.line, CompileError.OPERATION_SIZE_NOT_SPECIFIED,
            "operation size not specified"
        )
        if (dstRegister != null && srcRegister != null &&
            item.opcode.kind != OpcodeKind.SHIFT && dstRegister.width != srcRegister.width
        )
            throw CompileException(
                item.line, CompileError.OPERAND_SIZE_MISMATCH,
                "sizes don't match: ${dstRegister.name} и ${srcRegister.name}"
            )
        return size
    }

    private fun modeFor(line: Int, dst: Operand?, src: Operand?): AddressingMode = when (dst) {
        null if src == null -> AddressingMode.NONE
        is Operand.Reg if src is Operand.Reg -> AddressingMode.REG_REG
        is Operand.Reg if src is Operand.Imm -> AddressingMode.REG_IMM
        is Operand.Reg if src is Operand.Direct -> AddressingMode.REG_DIRECT
        is Operand.Reg if src is Operand.Indirect -> AddressingMode.REG_INDIRECT
        is Operand.Direct if src is Operand.Reg -> AddressingMode.DIRECT_REG
        is Operand.Indirect if src is Operand.Reg -> AddressingMode.INDIRECT_REG
        is Operand.Direct if src == null -> AddressingMode.ABSOLUTE
        is Operand.Indirect if src == null -> AddressingMode.INDIRECT_REG
        is Operand.Imm if src == null -> AddressingMode.REG_IMM
        is Operand.Reg if src == null -> AddressingMode.REG_REG
        else -> throw CompileException(
            line, CompileError.INVALID_OPERAND_COMBINATION,
            "not supported combination"
        )
    }

    private fun resolve(
        operand: Operand,
        asAddress: Boolean,
        line: Int,
        symbols: Map<String, Int>,
        memory: Memory
    ): Operand =
        when (operand) {
            is Operand.Imm ->
                if (asAddress) Operand.Direct(checkAddress(operand.value.toLong(), line, memory))
                else Operand.Imm(checkImmediate(operand.value.toLong(), line))

            is Operand.Direct -> Operand.Direct(
                checkAddress(
                    operand.address.toLong(),
                    line,
                    memory
                )
            )

            is Operand.Label -> {
                val address = symbolAddress(operand.name, line, symbols)
                if (operand.inBrackets || asAddress) Operand.Direct(address)
                else Operand.Imm(checkImmediate(address.toLong(), line))
            }

            else -> operand
        }

    private fun checkAddress(value: Long, line: Int, memory: Memory): Int {
        if (value < 0 || value > Translator.MAX_ADDRESS)
            throw CompileException(
                line, CompileError.VALUE_OUT_OF_RANGE,
                "address $value not in 0..${Translator.MAX_ADDRESS}"
            )
        val address = value.toInt()
        if (!MemoryMap.isInside(address, memory))
            throw CompileException(
                line, CompileError.INVALID_EFFECTIVE_ADDRESS,
                "address $value goes beyond (${memory.sizeBytes} bytes)"
            )
        if (!MemoryMap.isAligned(address))
            throw CompileException(
                line, CompileError.INVALID_EFFECTIVE_ADDRESS,
                "address $value doesn't match word"
            )
        return address
    }

    private fun symbolAddress(name: String, line: Int, symbols: Map<String, Int>): Int =
        symbols[name] ?: throw CompileException(
            line,
            CompileError.SYMBOL_UNDEFINED,
            "symbol `$name' not defined"
        )

    private fun checkImmediate(value: Long, line: Int): Int {
        if (value < Translator.MIN_IMMEDIATE || value > Translator.MAX_IMMEDIATE)
            throw CompileException(
                line, CompileError.VALUE_OUT_OF_RANGE,
                "$value doesn't fit in (${Translator.MIN_IMMEDIATE}..${Translator.MAX_IMMEDIATE}); "
            )
        return value.toInt()
    }

    private fun packData(item: DataItem, symbols: Map<String, Int>, words: MutableList<Int>) {
        val bytes = mutableListOf<Int>()
        for (value in item.values) when (value) {
            is DataValue.Num -> appendLittleEndian(bytes, value.value, item.directive.bytes)
            is DataValue.Bytes -> bytes.addAll(value.values)
            is DataValue.Ref -> {
                val address = symbolAddress(value.name, item.line, symbols)
                if (address > item.directive.maxValue)
                    throw CompileException(
                        item.line, CompileError.VALUE_OUT_OF_RANGE,
                        "address $address doesn't fit in ${item.directive.name.lowercase()}"
                    )
                appendLittleEndian(bytes, address.toLong(), item.directive.bytes)
            }
        }
        var index = 0
        while (index < bytes.size) {
            var word = 0
            for (b in 0 until Memory.WORD_BYTES)
                if (index + b < bytes.size) word = word or (bytes[index + b] shl (8 * b))
            words.add(word)
            index += Memory.WORD_BYTES
        }
    }

    private fun appendLittleEndian(bytes: MutableList<Int>, value: Long, count: Int) {
        for (b in 0 until count) bytes.add(((value ushr (8 * b)) and 0xFFL).toInt())
    }

    private fun Operand?.isMemory(): Boolean = this is Operand.Direct || this is Operand.Indirect
}