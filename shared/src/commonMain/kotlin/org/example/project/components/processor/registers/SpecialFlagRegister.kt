package org.example.project.components.processor.registers

import org.example.project.components.processor.utils.Flag
import org.example.project.components.processor.utils.Readable
import org.example.project.components.processor.utils.Writable

class SpecialFlagRegister(
    initial: Int = 0b10
) : Readable<Int>, Writable<Int> {

    private var bits: Int = sanitize(initial)

    override fun read(): Int = bits

    override fun write(newValue: Int): Boolean {
        bits = sanitize(newValue)
        return true
    }

    operator fun get(flag: Flag): Boolean =
        (bits ushr flag.bit) and 1 == 1

    operator fun set(flag: Flag, value: Boolean) {
        val mask = 1 shl flag.bit

        bits = sanitize(
            if (value) {
                bits or mask
            } else {
                bits and mask.inv()
            }
        )
    }

    private fun sanitize(value: Int): Int =
        (value and MODELED_FLAGS_MASK) or RESERVED_ONE

    companion object {
        private const val RESERVED_ONE = 0x2

        private const val MODELED_FLAGS_MASK = 0xFD5
    }
}