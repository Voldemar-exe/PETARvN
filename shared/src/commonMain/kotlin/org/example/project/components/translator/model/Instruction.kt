package org.example.project.components.translator.model

import org.example.project.components.translator.model.instruction.AddressingMode
import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize

data class Instruction(
    val opcode: Opcode,
    val size: OperandSize,
    val mode: AddressingMode,
    val dst: Operand? = null,
    val src: Operand? = null
)