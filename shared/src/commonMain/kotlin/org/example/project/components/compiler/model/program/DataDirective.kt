package org.example.project.components.compiler.model.program

import org.example.project.components.translator.model.instruction.OperandSize

enum class DataDirective(val size: OperandSize) {
    DB(OperandSize.BYTE),
    DW(OperandSize.WORD),
    DD(OperandSize.DWORD);

    val bytes: Int get() = size.bytes
    val minValue: Long get() = size.minValue
    val maxValue: Long get() = size.maxValue

    companion object {
        fun byMnemonic(name: String): DataDirective? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}