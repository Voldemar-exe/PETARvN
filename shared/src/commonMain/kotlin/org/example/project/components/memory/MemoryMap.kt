package org.example.project.components.memory

object MemoryMap {

    fun wordIndex(address: Int): Int = address / Memory.WORD_BYTES

    fun byteShift(address: Int): Int = (address % Memory.WORD_BYTES) * 8

    fun isAligned(address: Int): Boolean = address % Memory.WORD_BYTES == 0

    fun isInside(address: Int, memory: Memory): Boolean = address >= 0 && address < memory.sizeBytes

    fun isValid(address: Int, memory: Memory): Boolean = isInside(address, memory) && isAligned(address)
}