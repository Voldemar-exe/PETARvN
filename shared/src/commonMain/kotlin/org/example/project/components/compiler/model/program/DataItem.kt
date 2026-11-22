package org.example.project.components.compiler.model.program

data class DataItem(
    val line: Int,
    val directive: DataDirective,
    val values: List<DataValue>,
    val offset: Int
) {
    val byteLength: Int get() = values.sumOf { it.byteSize(directive) }
    val wordLength: Int get() = (byteLength + 3) / 4
}