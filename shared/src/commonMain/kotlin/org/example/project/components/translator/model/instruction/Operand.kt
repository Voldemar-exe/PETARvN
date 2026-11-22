package org.example.project.components.translator.model.instruction

sealed interface Operand {
    data class Reg(val register: Register) : Operand
    data class Imm(val value: Int) : Operand
    data class Direct(val address: Int) : Operand
    data class Indirect(val base: Register) : Operand
    data class Label(val name: String, val inBrackets: Boolean = false) : Operand
}