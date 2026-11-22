package org.example.project.components.processor.utils

object BitFields {

    fun extract(value: Int, mask: Int, shift: Int = 0): Int = (value ushr shift) and mask

    fun merge(old: Int, value: Int, mask: Int, shift: Int = 0): Int =
        (old and (mask shl shift).inv()) or ((value and mask) shl shift)

    fun isSet(value: Int, mask: Int): Boolean = value and mask != 0

    fun with(value: Int, mask: Int, enabled: Boolean): Int =
        if (enabled) value or mask else value and mask.inv()
}