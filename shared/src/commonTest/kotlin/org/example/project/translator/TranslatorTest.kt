package org.example.project.translator

import org.example.project.components.translator.Translator
import org.example.project.components.translator.model.Instruction
import org.example.project.components.translator.model.instruction.AddressingMode
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TranslatorTest {

    private val translator = Translator()

    private fun registerFor(size: OperandSize): Register = when (size) {
        OperandSize.BYTE -> Register.AL
        OperandSize.WORD -> Register.AX
        else -> Register.EAX
    }

    private fun sample(opcode: Opcode, mode: AddressingMode): Instruction {
        val size = when (opcode) {
            Opcode.JMP, Opcode.JZ, Opcode.JNZ, Opcode.JL, Opcode.JG, Opcode.JC, Opcode.JNC,
            Opcode.RET, Opcode.HLT, Opcode.NEWLINE, Opcode.PRINT_STRING -> OperandSize.NONE

            Opcode.PRINT_CHAR, Opcode.GET_CHAR -> OperandSize.BYTE
            else -> OperandSize.DWORD
        }
        val register = Operand.Reg(registerFor(size))
        val second = if (opcode.arity == 2)
            Operand.Reg(if (opcode == Opcode.SLL || opcode == Opcode.SLR) Register.CL else Register.EBX)
        else null
        return when (mode) {
            AddressingMode.NONE -> Instruction(opcode, size, mode)
            AddressingMode.REG_REG -> Instruction(opcode, size, mode, register, second)
            AddressingMode.REG_IMM ->
                if (opcode.arity == 2) Instruction(opcode, size, mode, register, Operand.Imm(7))
                else Instruction(opcode, size, mode, Operand.Imm(7))

            AddressingMode.REG_DIRECT -> Instruction(
                opcode,
                size,
                mode,
                register,
                Operand.Direct(16)
            )

            AddressingMode.REG_INDIRECT -> Instruction(
                opcode,
                size,
                mode,
                register,
                Operand.Indirect(Register.EBX)
            )

            AddressingMode.DIRECT_REG -> Instruction(
                opcode,
                size,
                mode,
                Operand.Direct(16),
                register
            )

            AddressingMode.INDIRECT_REG ->
                Instruction(
                    opcode,
                    size,
                    mode,
                    Operand.Indirect(Register.EBX),
                    if (opcode.arity == 2) register else null
                )

            AddressingMode.ABSOLUTE -> Instruction(opcode, size, mode, Operand.Direct(16))
        }
    }

    private fun word(
        opcode: Int,
        mode: Int,
        size: Int,
        dst: Int = 0,
        src: Int = 0,
        immediate: Int = 0
    ): Int =
        (opcode shl 26) or (mode shl 23) or (size shl 21) or (dst shl 18) or (src shl 15) or (immediate and 0x7FFF)

    @Test
    fun roundTripForEveryOpcodeAndMode() {
        for (opcode in Opcode.entries) for (mode in opcode.modes) {
            val instruction = sample(opcode, mode)
            assertEquals(
                instruction,
                translator.decode(translator.encode(instruction)),
                "пара ${opcode.name}/$mode"
            )
        }
    }

    @Test
    fun roundTripForAllRegisters() {
        for (register in Register.entries) {
            val instruction = Instruction(
                Opcode.MOV, register.width, AddressingMode.REG_REG,
                Operand.Reg(register), Operand.Reg(register)
            )
            assertEquals(
                instruction,
                translator.decode(translator.encode(instruction)),
                register.name
            )
        }
    }

    @Test
    fun byteAndWordMemoryAccessRoundTrip() {
        val cases = listOf(
            Instruction(
                Opcode.MOV, OperandSize.BYTE, AddressingMode.REG_INDIRECT,
                Operand.Reg(Register.AL), Operand.Indirect(Register.EBX)
            ),
            Instruction(
                Opcode.MOV, OperandSize.BYTE, AddressingMode.INDIRECT_REG,
                Operand.Indirect(Register.EBX), Operand.Reg(Register.AH)
            ),
            Instruction(
                Opcode.MOV, OperandSize.WORD, AddressingMode.REG_DIRECT,
                Operand.Reg(Register.AX), Operand.Direct(0)
            ),
            Instruction(
                Opcode.MOV, OperandSize.WORD, AddressingMode.DIRECT_REG,
                Operand.Direct(4), Operand.Reg(Register.SI)
            )
        )
        for (instruction in cases) assertEquals(
            instruction,
            translator.decode(translator.encode(instruction))
        )
    }

    @Test
    fun immediateBoundaries() {
        for (value in listOf(-16384, -1, 0, 16383)) {
            val instruction = Instruction(
                Opcode.ADD, OperandSize.DWORD, AddressingMode.REG_IMM,
                Operand.Reg(Register.EAX), Operand.Imm(value)
            )
            assertEquals(
                instruction,
                translator.decode(translator.encode(instruction)),
                "число $value"
            )
        }
    }

    @Test
    fun addressBoundaries() {
        for (address in listOf(0, 32767)) {
            val instruction = Instruction(
                Opcode.MOV, OperandSize.DWORD, AddressingMode.REG_DIRECT,
                Operand.Reg(Register.EAX), Operand.Direct(address)
            )
            assertEquals(
                instruction,
                translator.decode(translator.encode(instruction)),
                "адрес $address"
            )
        }
    }

    @Test
    fun knownEncodings() {
        assertEquals(
            0x3CE00000, translator.encode(
                Instruction(
                    Opcode.XOR, OperandSize.DWORD,
                    AddressingMode.REG_REG, Operand.Reg(Register.EAX), Operand.Reg(Register.EAX)
                )
            )
        )
        assertEquals(
            0x04F60000, translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD,
                    AddressingMode.REG_REG, Operand.Reg(Register.EBP), Operand.Reg(Register.ESP)
                )
            )
        )
        assertEquals(
            0x04B28000, translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.BYTE,
                    AddressingMode.REG_REG, Operand.Reg(Register.AH), Operand.Reg(Register.CH)
                )
            )
        )
        assertEquals(
            0x05607FFF, translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD,
                    AddressingMode.REG_IMM, Operand.Reg(Register.EAX), Operand.Imm(-1)
                )
            )
        )
        assertEquals(
            0x0D604000, translator.encode(
                Instruction(
                    Opcode.ADD, OperandSize.DWORD,
                    AddressingMode.REG_IMM, Operand.Reg(Register.EAX), Operand.Imm(-16384)
                )
            )
        )
        assertEquals(
            0x41600003, translator.encode(
                Instruction(
                    Opcode.SLL, OperandSize.DWORD,
                    AddressingMode.REG_IMM, Operand.Reg(Register.EAX), Operand.Imm(3)
                )
            )
        )
        assertEquals(
            0x44C08000, translator.encode(
                Instruction(
                    Opcode.SLR, OperandSize.WORD,
                    AddressingMode.REG_REG, Operand.Reg(Register.AX), Operand.Reg(Register.CL)
                )
            )
        )
        assertEquals(
            0x6D607FFB, translator.encode(
                Instruction(
                    Opcode.PRINT_DEC, OperandSize.DWORD,
                    AddressingMode.REG_IMM, Operand.Imm(-5)
                )
            )
        )
        assertEquals(
            0x64000000,
            translator.encode(Instruction(Opcode.RET, OperandSize.NONE, AddressingMode.NONE))
        )
        assertEquals(
            0x68000000,
            translator.encode(Instruction(Opcode.HLT, OperandSize.NONE, AddressingMode.NONE))
        )
        assertEquals(
            0x7C000000,
            translator.encode(Instruction(Opcode.NEWLINE, OperandSize.NONE, AddressingMode.NONE))
        )
    }

    @Test
    fun immediateOutOfRange() {
        for (value in listOf(16384, -16385, 100000)) {
            assertFailsWith<IllegalArgumentException> {
                translator.encode(
                    Instruction(
                        Opcode.ADD, OperandSize.DWORD, AddressingMode.REG_IMM,
                        Operand.Reg(Register.EAX), Operand.Imm(value)
                    )
                )
            }
        }
    }

    @Test
    fun addressOutOfRange() {
        for (address in listOf(-1, 32768)) {
            assertFailsWith<IllegalArgumentException> {
                translator.encode(
                    Instruction(
                        Opcode.MOV, OperandSize.DWORD, AddressingMode.REG_DIRECT,
                        Operand.Reg(Register.EAX), Operand.Direct(address)
                    )
                )
            }
        }
    }

    @Test
    fun encodeRejectsWrongModeForOpcode() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.ADD, OperandSize.DWORD, AddressingMode.REG_DIRECT,
                    Operand.Reg(Register.EAX), Operand.Direct(0)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.XCHG, OperandSize.DWORD, AddressingMode.REG_IMM,
                    Operand.Reg(Register.EAX), Operand.Imm(1)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.GET_DEC,
                    OperandSize.DWORD,
                    AddressingMode.REG_IMM,
                    Operand.Imm(1)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.JMP, OperandSize.NONE, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX)
                )
            )
        }
    }

    @Test
    fun encodeRejectsWrongArity() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.RET, OperandSize.NONE, AddressingMode.NONE,
                    Operand.Reg(Register.EAX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.INC, OperandSize.DWORD, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX), Operand.Reg(Register.EBX)
                )
            )
        }
    }

    @Test
    fun encodeRejectsSizeMismatch() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.ADD, OperandSize.DWORD, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX), Operand.Reg(Register.BX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.BYTE, AddressingMode.REG_DIRECT,
                    Operand.Reg(Register.EAX), Operand.Direct(0)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.PRINT_CHAR, OperandSize.DWORD, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.NONE, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX), Operand.Reg(Register.EBX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.PRINT_DEC,
                    OperandSize.NONE,
                    AddressingMode.REG_IMM,
                    Operand.Imm(5)
                )
            )
        }
    }

    @Test
    fun encodeRejectsWrongShiftCount() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.SLL, OperandSize.DWORD, AddressingMode.REG_REG,
                    Operand.Reg(Register.EAX), Operand.Reg(Register.BL)
                )
            )
        }
    }

    @Test
    fun encodeRejectsNonDwordBase() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD, AddressingMode.REG_INDIRECT,
                    Operand.Reg(Register.EAX), Operand.Indirect(Register.AX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD, AddressingMode.INDIRECT_REG,
                    Operand.Indirect(Register.BX), Operand.Reg(Register.EAX)
                )
            )
        }
    }

    @Test
    fun encodeRejectsWrongOperandKinds() {
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.JMP, OperandSize.NONE, AddressingMode.ABSOLUTE,
                    Operand.Indirect(Register.EBX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.ADD, OperandSize.DWORD, AddressingMode.REG_IMM,
                    Operand.Reg(Register.EAX), Operand.Reg(Register.EBX)
                )
            )
        }
        assertFailsWith<IllegalArgumentException> {
            translator.encode(
                Instruction(
                    Opcode.MOV, OperandSize.DWORD, AddressingMode.REG_DIRECT,
                    Operand.Reg(Register.EAX), Operand.Imm(4)
                )
            )
        }
    }

    @Test
    fun decodeRejectsUnknownOpcode() {
        assertFailsWith<IllegalArgumentException> { translator.decode(word(0, 1, 3)) }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(35, 0, 0)) }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(63, 1, 3)) }
    }

    @Test
    fun decodeRejectsInconsistentWords() {
        assertFailsWith<IllegalArgumentException> { translator.decode(word(3, 3, 3)) }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(1, 1, 0)) }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(18, 7, 3)) }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(16, 1, 3, src = 2)) }
        assertFailsWith<IllegalArgumentException> {
            translator.decode(
                word(
                    27,
                    2,
                    0,
                    immediate = 5
                )
            )
        }
        assertFailsWith<IllegalArgumentException> { translator.decode(word(32, 2, 3)) }
    }
}