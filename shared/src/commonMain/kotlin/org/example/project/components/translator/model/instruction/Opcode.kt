package org.example.project.components.translator.model.instruction

enum class Opcode(
    val code: Int,
    val arity: Int,
    val kind: OpcodeKind,
    vararg modes: AddressingMode
) {
    MOV(
        1,
        2,
        OpcodeKind.DATA,
        AddressingMode.REG_REG,
        AddressingMode.REG_IMM,
        AddressingMode.REG_DIRECT,
        AddressingMode.REG_INDIRECT,
        AddressingMode.DIRECT_REG,
        AddressingMode.INDIRECT_REG
    ),
    XCHG(
        2, 2, OpcodeKind.DATA, AddressingMode.REG_REG, AddressingMode.REG_DIRECT,
        AddressingMode.REG_INDIRECT, AddressingMode.DIRECT_REG, AddressingMode.INDIRECT_REG
    ),
    ADD(3, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    ADC(4, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    SUB(5, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    SBB(6, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    CMP(7, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    MUL(8, 1, OpcodeKind.ALU, AddressingMode.REG_REG),
    DIV(9, 1, OpcodeKind.ALU, AddressingMode.REG_REG),
    INC(10, 1, OpcodeKind.ALU, AddressingMode.REG_REG),
    DEC(11, 1, OpcodeKind.ALU, AddressingMode.REG_REG),
    NOT(12, 1, OpcodeKind.ALU, AddressingMode.REG_REG),
    AND(13, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    OR(14, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    XOR(15, 2, OpcodeKind.ALU, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    SLL(16, 2, OpcodeKind.SHIFT, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    SLR(17, 2, OpcodeKind.SHIFT, AddressingMode.REG_REG, AddressingMode.REG_IMM),
    JMP(18, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JZ(19, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JNZ(20, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JL(21, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JG(22, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JC(23, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    JNC(24, 1, OpcodeKind.JUMP, AddressingMode.ABSOLUTE),
    RET(25, 0, OpcodeKind.CONTROL, AddressingMode.NONE),
    HLT(26, 0, OpcodeKind.CONTROL, AddressingMode.NONE),
    PRINT_DEC(
        27, 1, OpcodeKind.PRINT_NUMBER, AddressingMode.REG_REG, AddressingMode.REG_IMM,
        AddressingMode.ABSOLUTE, AddressingMode.INDIRECT_REG
    ),
    PRINT_UDEC(
        28, 1, OpcodeKind.PRINT_NUMBER, AddressingMode.REG_REG, AddressingMode.REG_IMM,
        AddressingMode.ABSOLUTE, AddressingMode.INDIRECT_REG
    ),
    PRINT_CHAR(
        29, 1, OpcodeKind.PRINT_CHAR, AddressingMode.REG_REG, AddressingMode.REG_IMM,
        AddressingMode.ABSOLUTE, AddressingMode.INDIRECT_REG
    ),
    PRINT_STRING(
        30,
        1,
        OpcodeKind.PRINT_STRING,
        AddressingMode.ABSOLUTE,
        AddressingMode.INDIRECT_REG
    ),
    NEWLINE(31, 0, OpcodeKind.CONTROL, AddressingMode.NONE),
    GET_DEC(
        32,
        1,
        OpcodeKind.GET_NUMBER,
        AddressingMode.REG_REG,
        AddressingMode.ABSOLUTE,
        AddressingMode.INDIRECT_REG
    ),
    GET_UDEC(
        33,
        1,
        OpcodeKind.GET_NUMBER,
        AddressingMode.REG_REG,
        AddressingMode.ABSOLUTE,
        AddressingMode.INDIRECT_REG
    ),
    GET_CHAR(
        34,
        1,
        OpcodeKind.GET_CHAR,
        AddressingMode.REG_REG,
        AddressingMode.ABSOLUTE,
        AddressingMode.INDIRECT_REG
    );

    val modes: Set<AddressingMode> = modes.toSet()

    companion object {
        private val aliases =
            mapOf("shl" to SLL, "sal" to SLL, "shr" to SLR, "je" to JZ, "jne" to JNZ)
        private val nameIndex: Map<String, Opcode> =
            entries.associateBy { it.name.lowercase() } + aliases

        fun byMnemonic(name: String): Opcode? = nameIndex[name.lowercase()]

        fun fromCode(code: Int): Opcode? = entries.firstOrNull { it.code == code }
    }
}