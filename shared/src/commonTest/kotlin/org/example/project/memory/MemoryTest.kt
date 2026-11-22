package org.example.project.memory

import junit.framework.TestCase.assertEquals
import org.example.project.components.memory.Memory
import kotlin.test.Test
import kotlin.test.assertFailsWith

class MemoryTest {

    @Test fun defaultSize() { assertEquals(1024, Memory().sizeWords) }
    @Test fun customSize() { assertEquals(16, Memory(16).sizeWords) }

    @Test fun zeroInitialized() {
        val memory = Memory(4)
        for (index in 0 until 4) assertEquals(0, memory[index])
    }

    @Test fun readWrite() {
        val memory = Memory(4)
        memory[2] = -123
        assertEquals(-123, memory[2])
        memory[2] = 0x7FFFFFFF
        assertEquals(0x7FFFFFFF, memory[2])
    }

    @Test
    fun clear() {
        val memory = Memory(4)
        memory[0] = 1
        memory[3] = -1
        memory.clear()
        assertEquals(0, memory[0])
        assertEquals(0, memory[3])
    }

    @Test fun invalidSize() {
        assertFailsWith<IllegalArgumentException> { Memory(0) }
        assertFailsWith<IllegalArgumentException> { Memory(-1) }
    }

    @Test fun outOfBounds() {
        val memory = Memory(2)
        assertFailsWith<IndexOutOfBoundsException> { memory[2] }
        assertFailsWith<IndexOutOfBoundsException> { memory[2] = 0 }
    }
}