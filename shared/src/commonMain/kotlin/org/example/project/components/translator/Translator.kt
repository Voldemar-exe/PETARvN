package org.example.project.components.translator

import org.example.project.components.translator.model.Instruction
import org.example.project.components.translator.model.instruction.AddressingMode
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register

class Translator : InstructionCodec {

    override fun encode(instruction: Instruction): Int {
        validate(instruction)
        val dst = instruction.dst
        val src = instruction.src
        var dstCode = 0
        var srcCode = 0
        var immediate = 0
        when (instruction.mode) {
            AddressingMode.NONE -> Unit
            AddressingMode.REG_REG -> {
                dstCode = (dst as Operand.Reg).register.index
                if (src != null) srcCode = (src as Operand.Reg).register.index
            }

            AddressingMode.REG_IMM -> {
                if (instruction.opcode.arity == 2) {
                    dstCode = (dst as Operand.Reg).register.index
                    immediate = (src as Operand.Imm).value and IMMEDIATE_MASK
                } else {
                    immediate = (dst as Operand.Imm).value and IMMEDIATE_MASK
                }
            }

            AddressingMode.REG_DIRECT -> {
                dstCode = (dst as Operand.Reg).register.index
                immediate = (src as Operand.Direct).address
            }

            AddressingMode.REG_INDIRECT -> {
                dstCode = (dst as Operand.Reg).register.index
                srcCode = (src as Operand.Indirect).base.index
            }

            AddressingMode.DIRECT_REG -> {
                immediate = (dst as Operand.Direct).address
                srcCode = (src as Operand.Reg).register.index
            }

            AddressingMode.INDIRECT_REG -> {
                dstCode = (dst as Operand.Indirect).base.index
                if (src != null) srcCode = (src as Operand.Reg).register.index
            }

            AddressingMode.ABSOLUTE -> immediate = (dst as Operand.Direct).address
        }
        return (instruction.opcode.code shl OPCODE_SHIFT) or
                (instruction.mode.code shl MODE_SHIFT) or
                (instruction.size.code shl SIZE_SHIFT) or
                (dstCode shl DST_SHIFT) or
                (srcCode shl SRC_SHIFT) or
                immediate
    }

    override fun decode(word: Int): Instruction {
        val opcode = Opcode.fromCode((word ushr OPCODE_SHIFT) and 0x3F)
            ?: throw IllegalArgumentException("Unknown Opcode: ${(word ushr OPCODE_SHIFT) and 0x3F}")
        val mode = AddressingMode.fromCode((word ushr MODE_SHIFT) and 0x7)
        val size = OperandSize.fromCode((word ushr SIZE_SHIFT) and 0x3)
        val dstCode = (word ushr DST_SHIFT) and 0x7
        val srcCode = (word ushr SRC_SHIFT) and 0x7
        val rawImmediate = word and IMMEDIATE_MASK

        fun registerOperand(code: Int, registerSize: OperandSize): Operand.Reg {
            val register = Register.fromCode(code, registerSize)
                ?: throw IllegalArgumentException("No register $code for $registerSize size")
            return Operand.Reg(register)
        }

        val instruction = when (mode) {
            AddressingMode.NONE -> Instruction(opcode, size, mode)
            AddressingMode.REG_REG -> {
                val source = if (opcode.arity == 2) {
                    if (opcode in SHIFTS) {
                        require(srcCode == Register.CL.index) { "Counter must be in CL" }
                        Operand.Reg(Register.CL)
                    } else registerOperand(srcCode, size)
                } else null
                Instruction(opcode, size, mode, registerOperand(dstCode, size), source)
            }

            AddressingMode.REG_IMM ->
                if (opcode.arity == 2)
                    Instruction(
                        opcode,
                        size,
                        mode,
                        registerOperand(dstCode, size),
                        Operand.Imm(signExtend(rawImmediate))
                    )
                else
                    Instruction(opcode, size, mode, Operand.Imm(signExtend(rawImmediate)))

            AddressingMode.REG_DIRECT ->
                Instruction(
                    opcode,
                    size,
                    mode,
                    registerOperand(dstCode, size),
                    Operand.Direct(rawImmediate)
                )

            AddressingMode.REG_INDIRECT ->
                Instruction(
                    opcode, size, mode, registerOperand(dstCode, size),
                    Operand.Indirect(registerOperand(srcCode, OperandSize.DWORD).register)
                )

            AddressingMode.DIRECT_REG ->
                Instruction(
                    opcode,
                    size,
                    mode,
                    Operand.Direct(rawImmediate),
                    registerOperand(srcCode, size)
                )

            AddressingMode.INDIRECT_REG ->
                Instruction(
                    opcode, size, mode,
                    Operand.Indirect(registerOperand(dstCode, OperandSize.DWORD).register),
                    if (opcode.arity == 2) registerOperand(srcCode, size) else null
                )

            AddressingMode.ABSOLUTE ->
                Instruction(opcode, size, mode, Operand.Direct(rawImmediate))
        }
        validate(instruction)
        return instruction
    }

    private fun validate(instruction: Instruction) {
        val opcode = instruction.opcode
        val mode = instruction.mode
        val size = instruction.size
        require(mode in opcode.modes) { "Instruction ${opcode.name} do not support $mode address mode" }
        when (opcode.arity) {
            0 -> require(instruction.dst == null && instruction.src == null) { "${opcode.name} doesn't have operands" }
            1 -> require(instruction.dst != null && instruction.src == null) { "${opcode.name} has only one operands" }
            else -> require(instruction.dst != null && instruction.src != null) { "${opcode.name} has two operands" }
        }
        when (opcode) {
            Opcode.JMP, Opcode.JZ, Opcode.JNZ, Opcode.JL, Opcode.JG, Opcode.JC, Opcode.JNC,
            Opcode.RET, Opcode.HLT, Opcode.NEWLINE, Opcode.PRINT_STRING ->
                require(size == OperandSize.NONE) { "${opcode.name} goes without size" }

            Opcode.PRINT_CHAR, Opcode.GET_CHAR ->
                require(size == OperandSize.BYTE) { "${opcode.name} works only with byte" }

            else -> require(size != OperandSize.NONE) { "${opcode.name} goes with operand size" }
        }
        when (mode) {
            AddressingMode.NONE -> Unit
            AddressingMode.REG_REG -> {
                requireRegister(instruction.dst, size)
                if (opcode.arity == 2) {
                    val source = requireRegister(
                        instruction.src,
                        if (opcode in SHIFTS) OperandSize.BYTE else size
                    )
                    if (opcode in SHIFTS) require(source == Register.CL) { "Counter must be in CL" }
                }
            }

            AddressingMode.REG_IMM ->
                if (opcode.arity == 2) {
                    requireRegister(instruction.dst, size)
                    requireImmediate(instruction.src)
                } else requireImmediate(instruction.dst)

            AddressingMode.REG_DIRECT -> {
                requireRegister(instruction.dst, size)
                requireAddress(instruction.src)
            }

            AddressingMode.REG_INDIRECT -> {
                requireRegister(instruction.dst, size)
                requireBase(instruction.src)
            }

            AddressingMode.DIRECT_REG -> {
                requireAddress(instruction.dst)
                requireRegister(instruction.src, size)
            }

            AddressingMode.INDIRECT_REG -> {
                requireBase(instruction.dst)
                if (opcode.arity == 2) requireRegister(instruction.src, size)
            }

            AddressingMode.ABSOLUTE -> requireAddress(instruction.dst)
        }
    }

    private fun requireRegister(operand: Operand?, size: OperandSize): Register {
        require(operand is Operand.Reg) { "Expected register, receive  $operand" }
        require(operand.register.width == size) {
            "Register ${operand.register.name} size doesn't match operand size $size"
        }
        return operand.register
    }

    private fun requireImmediate(operand: Operand?): Int {
        require(operand is Operand.Imm) { "Expected num, receive: $operand" }
        require(operand.value in MIN_IMMEDIATE..MAX_IMMEDIATE) {
            "Num ${operand.value} doesn't fit in15 bits ($MIN_IMMEDIATE..$MAX_IMMEDIATE)"
        }
        return operand.value
    }

    private fun requireAddress(operand: Operand?): Int {
        require(operand is Operand.Direct) { "Expected address, receive $operand" }
        require(operand.address in 0..MAX_ADDRESS) { "Address ${operand.address} not in 0..$MAX_ADDRESS" }
        return operand.address
    }

    private fun requireBase(operand: Operand?): Register {
        require(operand is Operand.Indirect) { "Expected address, receive: $operand" }
        require(operand.base.width == OperandSize.DWORD) { "Address must be in 32-bit register only" }
        return operand.base
    }

    private fun signExtend(raw: Int): Int =
        if (raw and 0x4000 != 0) raw or IMMEDIATE_MASK.inv() else raw

    companion object {
        const val OPCODE_SHIFT = 26
        const val MODE_SHIFT = 23
        const val SIZE_SHIFT = 21
        const val DST_SHIFT = 18
        const val SRC_SHIFT = 15
        const val IMMEDIATE_MASK = 0x7FFF
        const val MIN_IMMEDIATE = -16384
        const val MAX_IMMEDIATE = 16383
        const val MAX_ADDRESS = 32767
        private val SHIFTS = setOf(Opcode.SLL, Opcode.SLR)
    }
}