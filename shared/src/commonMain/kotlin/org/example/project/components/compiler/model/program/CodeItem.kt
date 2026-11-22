package org.example.project.components.compiler.model.program

import org.example.project.components.translator.model.instruction.Opcode
import org.example.project.components.translator.model.instruction.Operand
import org.example.project.components.translator.model.instruction.OperandSize

data class CodeItem(
    val line: Int,
    val opcode: Opcode,
    val explicitSize: OperandSize,
    val dst: Operand?,
    val src: Operand?
)