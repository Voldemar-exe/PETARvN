package org.example.project.components.processor.registers

import org.example.project.components.processor.utils.Readable
import org.example.project.components.processor.utils.Writable

class GeneralPurposeRegister<T : Number> private constructor(
    val width: Int,
    private val toType: (Int) -> T,
    value: T
) : Readable<T>, Writable<T> {

    internal var bits: Int = normalize(value.toInt())

    private fun normalize(value: Int): Int =
        when (width) {
            8 -> value and 0xFF
            16 -> value and 0xFFFF
            32 -> value
            else -> error("Unsupported register width: $width")
        }

    override fun read(): T = toType(bits)

    override fun write(newValue: T): Boolean {
        bits = normalize(newValue.toInt())
        return true
    }

    companion object {

        fun create8BRegister(
            v: Byte = 0
        ): GeneralPurposeRegister<Byte> =
            GeneralPurposeRegister(8, Int::toByte, v)

        fun create16BRegister(
            v: Short = 0
        ): GeneralPurposeRegister<Short> =
            GeneralPurposeRegister(16, Int::toShort, v)

        fun create32BRegister(
            v: Int = 0
        ): GeneralPurposeRegister<Int> =
            GeneralPurposeRegister(32, Int::toInt, v)
    }
}