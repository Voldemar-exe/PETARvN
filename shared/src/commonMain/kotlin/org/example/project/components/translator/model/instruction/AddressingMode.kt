package org.example.project.components.translator.model.instruction

enum class AddressingMode(val code: Int) {
    NONE(0),
    REG_REG(1),
    REG_IMM(2),
    REG_DIRECT(3),
    REG_INDIRECT(4),
    DIRECT_REG(5),
    INDIRECT_REG(6),
    ABSOLUTE(7);

    companion object {
        fun fromCode(code: Int): AddressingMode = entries.first { it.code == code }
    }
}