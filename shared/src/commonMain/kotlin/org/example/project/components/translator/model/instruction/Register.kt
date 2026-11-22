package org.example.project.components.translator.model.instruction

enum class Register(val index: Int, val width: OperandSize) {
    EAX(0, OperandSize.DWORD),
    ECX(1, OperandSize.DWORD),
    EDX(2, OperandSize.DWORD),
    EBX(3, OperandSize.DWORD),
    ESP(4, OperandSize.DWORD),
    EBP(5, OperandSize.DWORD),
    ESI(6, OperandSize.DWORD),
    EDI(7, OperandSize.DWORD),

    AX(0, OperandSize.WORD),
    CX(1, OperandSize.WORD),
    DX(2, OperandSize.WORD),
    BX(3, OperandSize.WORD),
    SP(4, OperandSize.WORD),
    BP(5, OperandSize.WORD),
    SI(6, OperandSize.WORD),
    DI(7, OperandSize.WORD),

    AL(0, OperandSize.BYTE),
    CL(1, OperandSize.BYTE),
    DL(2, OperandSize.BYTE),
    BL(3, OperandSize.BYTE),
    AH(4, OperandSize.BYTE),
    CH(5, OperandSize.BYTE),
    DH(6, OperandSize.BYTE),
    BH(7, OperandSize.BYTE);

    companion object {
        private val nameIndex = entries.associateBy { it.name.lowercase() }

        fun byName(name: String): Register? = nameIndex[name.lowercase()]

        fun fromCode(index: Int, size: OperandSize): Register? =
            entries.firstOrNull { it.index == index && it.width == size }
    }
}