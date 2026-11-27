package org.example.project.components.processor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.example.project.components.memory.Memory
import org.example.project.components.memory.MemoryMap
import org.example.project.components.processor.utils.BitFields
import org.example.project.components.runtime.model.ExecutionResult
import org.example.project.components.runtime.model.RuntimeError
import org.example.project.components.translator.InstructionCodec
import org.example.project.components.translator.Translator
import org.example.project.components.translator.model.Instruction
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register

class Processor(
    private val memory: Memory,
    private val codec: InstructionCodec = Translator(),
    private val output: (String) -> Unit = {},
    private val input: () -> String? = { null }
) {

    private var current = ProcessorState()
    private val stateFlow = MutableStateFlow(current.copy())

    val state: StateFlow<ProcessorState> = stateFlow.asStateFlow()

    var isHalted: Boolean = false
        private set

    fun reset(entryPoint: Int = 0) {
        current = ProcessorState(
            eip = entryPoint,
            esp = memory.sizeBytes,
            eic = entryPoint,
            eipVal = memory[entryPoint/Memory.WORD_BYTES],
            eicVal = memory[entryPoint/Memory.WORD_BYTES]
        )
        isHalted = false
        publish()
    }

    fun step(): ExecutionResult {
        if (isHalted) return ExecutionResult.Halted(current.eip)
        val address = current.eip
        return try {
            val instruction = fetch(address)
            current.eic = address
            current.eip = address + Memory.WORD_BYTES
            current.eicVal = memory[address/Memory.WORD_BYTES]
            current.eipVal = memory[(address + Memory.WORD_BYTES)/Memory.WORD_BYTES]
            execute(instruction, address)
        } catch (fault: ProcessorFault) {
            isHalted = true
            ExecutionResult.Failed(
                address,
                fault.error,
                fault.message ?: fault.error.defaultMessage
            )
        } finally {
            publish()
        }
    }

    fun writeRegister(name: String, value: Long): Boolean {
        val register = Register.byName(name) ?: return false
        val size = register.width
        if (value < size.minValue || value > size.maxValue) return false
        current.write(register, value.toInt())
        publish()
        return true
    }

    fun setInstructionPointer(address: Int) {
        current.eip = address
        current.eipVal = memory[(address + Memory.WORD_BYTES)/Memory.WORD_BYTES]
        publish()
    }

    private fun publish() {
        stateFlow.value = current.copy()
    }

    private fun fetch(address: Int): Instruction {
        checkAddress(address)
        val word = memory[MemoryMap.wordIndex(address)]
        return try {
            codec.decode(word)
        } catch (error: IllegalArgumentException) {
            throw ProcessorFault(
                RuntimeError.INVALID_OPCODE,
                "Unknown instruction 0x${word.toUInt().toString(16)} by $address"
            )
        }
    }

    private fun execute(instruction: Instruction, address: Int): ExecutionResult {
        val opcode = instruction.opcode
        val size = instruction.size
        when (opcode) {
            Opcode.MOV -> writeOperand(
                instruction.dst!!,
                size,
                readOperand(instruction.src!!, size)
            )

            Opcode.XCHG -> {
                val first = readOperand(instruction.dst!!, size)
                val second = readOperand(instruction.src!!, size)
                writeOperand(instruction.dst, size, second)
                writeOperand(instruction.src, size, first)
            }

            Opcode.ADD -> writeOperand(
                instruction.dst!!, size,
                addValues(
                    size,
                    readOperand(instruction.dst, size),
                    readOperand(instruction.src!!, size),
                    0
                )
            )

            Opcode.ADC -> writeOperand(
                instruction.dst!!, size,
                addValues(
                    size,
                    readOperand(instruction.dst, size),
                    readOperand(instruction.src!!, size),
                    carryIn()
                )
            )

            Opcode.SUB -> writeOperand(
                instruction.dst!!, size,
                subValues(
                    size,
                    readOperand(instruction.dst, size),
                    readOperand(instruction.src!!, size),
                    0
                )
            )

            Opcode.SBB -> writeOperand(
                instruction.dst!!, size,
                subValues(
                    size,
                    readOperand(instruction.dst, size),
                    readOperand(instruction.src!!, size),
                    carryIn()
                )
            )

            Opcode.CMP -> subValues(
                size,
                readOperand(instruction.dst!!, size),
                readOperand(instruction.src!!, size),
                0
            )

            Opcode.AND, Opcode.OR, Opcode.XOR -> logic(instruction)
            Opcode.NOT -> writeOperand(
                instruction.dst!!,
                size,
                readOperand(instruction.dst, size).inv() and size.mask
            )

            Opcode.INC -> increment(instruction, 1)
            Opcode.DEC -> increment(instruction, -1)
            Opcode.SLL, Opcode.SLR -> shift(instruction)
            Opcode.MUL -> multiply(instruction)
            Opcode.DIV -> divide(instruction)
            Opcode.JMP, Opcode.JZ, Opcode.JNZ, Opcode.JL, Opcode.JG, Opcode.JC, Opcode.JNC ->
                if (jumpTaken(opcode)) {
                    current.eip = jumpTarget(instruction)
                    current.eipVal = memory[(current.eip + Memory.WORD_BYTES)/Memory.WORD_BYTES]
                }

            Opcode.RET, Opcode.HLT -> {
                isHalted = true
                return ExecutionResult.Halted(address)
            }

            Opcode.PRINT_DEC, Opcode.PRINT_UDEC, Opcode.PRINT_CHAR -> printValue(instruction)
            Opcode.PRINT_STRING -> printString(instruction)
            Opcode.NEWLINE -> output("\n")
            Opcode.GET_DEC, Opcode.GET_UDEC, Opcode.GET_CHAR -> readInput(instruction)
        }
        return ExecutionResult.Executed(address, instruction)
    }

    private fun carryIn(): Int = if (current.cf) 1 else 0

    private fun addValues(size: OperandSize, first: Int, second: Int, carry: Int): Int {
        val limit = size.maxValue
        val a = first.toLong() and limit
        val b = second.toLong() and limit
        val sum = a + b + carry
        val result = (sum and limit).toInt()
        current.cf = sum > limit
        current.of = ((a.toInt() xor result) and (b.toInt() xor result) and size.signBit) != 0
        setResultFlags(result, size)
        return result
    }

    private fun subValues(size: OperandSize, first: Int, second: Int, borrow: Int): Int {
        val limit = size.maxValue
        val a = first.toLong() and limit
        val b = second.toLong() and limit
        val difference = a - b - borrow
        val result = (difference and limit).toInt()
        current.cf = difference < 0
        current.of = ((a.toInt() xor b.toInt()) and (a.toInt() xor result) and size.signBit) != 0
        setResultFlags(result, size)
        return result
    }

    private fun setResultFlags(result: Int, size: OperandSize) {
        current.sf = result and size.signBit != 0
        current.zf = result == 0
    }

    private fun increment(instruction: Instruction, delta: Int) {
        val size = instruction.size
        val carry = current.cf
        val value = readOperand(instruction.dst!!, size)
        val result = if (delta > 0) addValues(size, value, 1, 0) else subValues(size, value, 1, 0)
        current.cf = carry
        writeOperand(instruction.dst, size, result)
    }

    private fun logic(instruction: Instruction) {
        val size = instruction.size
        val first = readOperand(instruction.dst!!, size)
        val second = readOperand(instruction.src!!, size)
        val result = when (instruction.opcode) {
            Opcode.AND -> first and second
            Opcode.OR -> first or second
            else -> first xor second
        } and size.mask
        current.cf = false
        current.of = false
        setResultFlags(result, size)
        writeOperand(instruction.dst, size, result)
    }

    private fun shift(instruction: Instruction) {
        val size = instruction.size
        val value = readOperand(instruction.dst!!, size)
        val count = readOperand(instruction.src!!, size) and COUNT_MASK
        if (count == 0) return
        val bits = size.bits
        val left = instruction.opcode == Opcode.SLL
        val result: Int
        if (count >= bits) {
            result = 0
            current.cf = false
        } else if (left) {
            current.cf = (value ushr (bits - count)) and 1 != 0
            result = (value shl count) and size.mask
            if (count == 1) current.of = (result xor value) and size.signBit != 0
        } else {
            current.cf = (value ushr (count - 1)) and 1 != 0
            result = (value ushr count) and size.mask
            if (count == 1) current.of = value and size.signBit != 0
        }
        setResultFlags(result, size)
        writeOperand(instruction.dst, size, result)
    }

    private fun multiply(instruction: Instruction) {
        val size = instruction.size
        val accumulator = when (size) {
            OperandSize.BYTE -> Register.AL
            OperandSize.WORD -> Register.AX
            else -> Register.EAX
        }
        val first = current.read(accumulator)
        val second = readOperand(instruction.dst!!, size)
        val high: Int
        when (size) {
            OperandSize.BYTE -> {
                val product = first * second
                current.write(Register.AX, product and OperandSize.WORD.mask)
                high = (product ushr 8) and OperandSize.BYTE.mask
            }

            OperandSize.WORD -> {
                val product = first.toLong() * second.toLong()
                current.write(Register.AX, (product and OperandSize.WORD.maxValue).toInt())
                high = ((product ushr 16) and OperandSize.WORD.maxValue).toInt()
                current.write(Register.DX, high)
            }

            else -> {
                val product = first.toUInt().toULong() * second.toUInt().toULong()
                current.write(Register.EAX, product.toUInt().toInt())
                high = (product shr 32).toInt()
                current.write(Register.EDX, high)
            }
        }
        current.cf = high != 0
        current.of = current.cf
    }

    private fun divide(instruction: Instruction) {
        val size = instruction.size
        val divisor = readOperand(instruction.dst!!, size)
        if (divisor == 0) throw ProcessorFault(RuntimeError.DIVISION_BY_ZERO, "Division by zero")
        when (size) {
            OperandSize.BYTE -> {
                val dividend = current.read(Register.AX)
                val quotient = dividend / divisor
                if (quotient > OperandSize.BYTE.mask)
                    throw ProcessorFault(
                        RuntimeError.DIVISION_OVERFLOW,
                        "$quotient doesn't fit in AL"
                    )
                current.write(Register.AL, quotient)
                current.write(Register.AH, dividend % divisor)
            }

            OperandSize.WORD -> {
                val dividend =
                    (current.read(Register.DX).toLong() shl 16) or current.read(Register.AX)
                        .toLong()
                val quotient = dividend / divisor
                if (quotient > OperandSize.WORD.maxValue)
                    throw ProcessorFault(
                        RuntimeError.DIVISION_OVERFLOW,
                        "$quotient doesn't fit in AX"
                    )
                current.write(Register.AX, quotient.toInt())
                current.write(Register.DX, (dividend % divisor).toInt())
            }

            else -> {
                val dividend = (current.read(Register.EDX).toUInt().toULong() shl 32) or
                        current.read(Register.EAX).toUInt().toULong()
                val divider = divisor.toUInt().toULong()
                val quotient = dividend / divider
                if (quotient > OperandSize.DWORD.maxValue.toULong())
                    throw ProcessorFault(
                        RuntimeError.DIVISION_OVERFLOW,
                        "$quotient doesn't fit in EAX"
                    )
                current.write(Register.EAX, quotient.toInt())
                current.write(Register.EDX, (dividend % divider).toInt())
            }
        }
    }

    private fun jumpTaken(opcode: Opcode): Boolean = when (opcode) {
        Opcode.JZ -> current.zf
        Opcode.JNZ -> !current.zf
        Opcode.JL -> current.sf != current.of
        Opcode.JG -> !current.zf && current.sf == current.of
        Opcode.JC -> current.cf
        Opcode.JNC -> !current.cf
        else -> true
    }

    private fun jumpTarget(instruction: Instruction): Int =
        (instruction.dst as? Operand.Direct)?.address
            ?: throw ProcessorFault(RuntimeError.INVALID_OPCODE, "Jump without address")

    private fun printValue(instruction: Instruction) {
        val size = instruction.size
        val value = readOperand(instruction.dst!!, size)
        val text = when (instruction.opcode) {
            Opcode.PRINT_CHAR -> (value and OperandSize.BYTE.mask).toChar().toString()
            Opcode.PRINT_UDEC ->
                if (size == OperandSize.DWORD) value.toUInt()
                    .toString() else (value and size.mask).toString()

            else -> when (size) {
                OperandSize.BYTE -> value.toByte().toString()
                OperandSize.WORD -> value.toShort().toString()
                else -> value.toString()
            }
        }
        output(text)
    }

    private fun printString(instruction: Instruction) {
        var address = addressOf(instruction.dst!!)
        val text = StringBuilder()
        try {
            while (true) {
                val byte = readByte(address)
                if (byte == 0) break
                text.append(byte.toChar())
                address++
            }
        } finally {
            if (text.isNotEmpty()) output(text.toString())
        }
    }

    private fun readInput(instruction: Instruction) {
        val size = instruction.size
        val line = input()
            ?: throw ProcessorFault(RuntimeError.INPUT_UNAVAILABLE, "Input without data")
        val value = if (instruction.opcode == Opcode.GET_CHAR) {
            if (line.isEmpty() || line[0].code > OperandSize.BYTE.mask)
                throw ProcessorFault(
                    RuntimeError.INPUT_INVALID,
                    "Expected one byte symbol received '$line'"
                )
            line[0].code
        } else {
            val number = line.trim().toLongOrNull()
                ?: throw ProcessorFault(
                    RuntimeError.INPUT_INVALID,
                    "Expected num received '$line'"
                )
            val unsigned = instruction.opcode == Opcode.GET_UDEC
            val min = if (unsigned) 0L else size.minValue
            val max = if (unsigned) size.maxValue else size.signedMaxValue
            if (number !in min..max)
                throw ProcessorFault(
                    RuntimeError.INPUT_INVALID,
                    "$number doesn't fit in ${size.bytes}"
                )
            number.toInt()
        }
        writeOperand(instruction.dst!!, size, value)
    }

    private fun readOperand(operand: Operand, size: OperandSize): Int = when (operand) {
        is Operand.Reg -> current.read(operand.register)
        is Operand.Imm -> operand.value and size.mask
        is Operand.Direct -> readMemory(operand.address, size)
        is Operand.Indirect -> readMemory(current.read(operand.base), size)
        is Operand.Label -> throw ProcessorFault(
            RuntimeError.INVALID_OPCODE,
            "Prohibited label '${operand.name}'"
        )
    }

    private fun writeOperand(operand: Operand, size: OperandSize, value: Int) {
        when (operand) {
            is Operand.Reg -> current.write(operand.register, value)
            is Operand.Direct -> writeMemory(operand.address, size, value)
            is Operand.Indirect -> writeMemory(current.read(operand.base), size, value)
            else -> throw ProcessorFault(
                RuntimeError.INVALID_OPCODE,
                "Operand can't receive result"
            )
        }
    }

    private fun readMemory(address: Int, size: OperandSize): Int {
        checkAddress(address)
        return BitFields.extract(memory[MemoryMap.wordIndex(address)], size.mask)
    }

    private fun writeMemory(address: Int, size: OperandSize, value: Int) {
        checkAddress(address)
        val index = MemoryMap.wordIndex(address)
        memory[index] = BitFields.merge(memory[index], value, size.mask)
    }

    private fun readByte(address: Int): Int {
        if (!MemoryMap.isInside(address, memory))
            throw ProcessorFault(
                RuntimeError.INVALID_ADDRESS,
                "$address overflow"
            )
        return BitFields.extract(
            memory[MemoryMap.wordIndex(address)],
            OperandSize.BYTE.mask,
            MemoryMap.byteShift(address)
        )
    }

    private fun addressOf(operand: Operand): Int = when (operand) {
        is Operand.Direct -> operand.address
        is Operand.Indirect -> current.read(operand.base)
        else -> throw ProcessorFault(RuntimeError.INVALID_OPCODE, "Expected address")
    }

    private fun checkAddress(address: Int) {
        if (!MemoryMap.isInside(address, memory))
            throw ProcessorFault(
                RuntimeError.INVALID_ADDRESS,
                "$address overflow"
            )
        if (!MemoryMap.isAligned(address))
            throw ProcessorFault(RuntimeError.INVALID_ADDRESS, "$address doesn't support machine word")
    }

    companion object {
        const val COUNT_MASK = 0x1F
    }
}

private class ProcessorFault(val error: RuntimeError, message: String) : Exception(message)