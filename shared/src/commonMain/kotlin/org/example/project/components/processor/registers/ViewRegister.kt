package org.example.project.components.processor.registers

import org.example.project.components.processor.utils.Readable
import org.example.project.components.processor.utils.Writable

class ViewRegister<T : Number> private constructor(
    private val parent: GeneralPurposeRegister<*>,
    val width: Int,
    val offset: Int,
    private val toType: (Int) -> T
) : Readable<T>, Writable<T> {

    init {
        require(width == 8 || width == 16 || width == 32) {
            "Unsupported view width: $width"
        }

        require(
            offset >= 0 &&
                    offset <= parent.width - width
        ) {
            "View [$offset..${offset + width}) " +
                    "outside ${parent.width}-bit register"
        }
    }

    private val mask: Int =
        when (width) {
            8 -> 0xFF
            16 -> 0xFFFF
            32 -> -1
            else -> error("Unsupported view width: $width")
        }

    private val shiftedMask: Int =
        mask shl offset

    override fun read(): T =
        toType((parent.bits ushr offset) and mask)

    override fun write(newValue: T): Boolean {
        val value = newValue.toInt() and mask

        parent.bits =
            (parent.bits and shiftedMask.inv()) or
                    (value shl offset)

        return true
    }

    companion object {

        fun create8BRegister(
            parent: GeneralPurposeRegister<*>,
            offset: Int
        ): ViewRegister<Byte> =
            ViewRegister(
                parent,
                8,
                offset,
                Int::toByte
            )

        fun create16BRegister(
            parent: GeneralPurposeRegister<*>,
            offset: Int
        ): ViewRegister<Short> =
            ViewRegister(
                parent,
                16,
                offset,
                Int::toShort
            )

        fun create32BRegister(
            parent: GeneralPurposeRegister<*>,
            offset: Int = 0
        ): ViewRegister<Int> =
            ViewRegister(
                parent,
                32,
                offset,
                Int::toInt
            )
    }
}