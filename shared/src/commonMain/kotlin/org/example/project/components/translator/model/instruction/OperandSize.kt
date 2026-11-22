package org.example.project.components.translator.model.instruction

enum class OperandSize(val bytes: Int, val code: Int, val maxValue: Long) {
    NONE(0, 0, 0L),
    BYTE(1, 1, 255L),
    WORD(2, 2, 65535L),
    DWORD(4, 3, 4294967295L);

    val bits: Int get() = bytes * 8
    val mask: Int get() = maxValue.toInt()
    val signBit: Int get() = mask xor (mask ushr 1)
    val signedMaxValue: Long get() = maxValue shr 1
    val minValue: Long get() = -(signedMaxValue + 1)

    companion object {
        fun fromCode(code: Int): OperandSize = entries.first { it.code == code }
    }
}