package org.example.project.register

import org.example.project.components.processor.registers.GeneralPurposeRegister
import org.example.project.components.processor.registers.ViewRegister
import org.junit.Assert.assertThrows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ViewRegisterTest {

    @Test
    fun `8 bit view initialization`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create8BRegister(parent, 0)

        assertEquals(8, view.width)
        assertEquals(0, view.offset)
        assertEquals(0x78, view.read().toInt() and 0xFF)
    }

    @Test
    fun `16 bit view initialization`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create16BRegister(parent, 0)

        assertEquals(16, view.width)
        assertEquals(0, view.offset)
        assertEquals(0x5678, view.read().toInt() and 0xFFFF)
    }

    @Test
    fun `32 bit view initialization`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create32BRegister(parent)

        assertEquals(32, view.width)
        assertEquals(0, view.offset)
        assertEquals(0x12345678, view.read())
    }

    @Test
    fun `8 bit view reads arbitrary offset`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create8BRegister(parent, 16)

        assertEquals(0x34, view.read().toInt() and 0xFF)
    }

    @Test
    fun `16 bit view reads arbitrary valid offset`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create16BRegister(parent, 8)

        assertEquals(0x3456, view.read().toInt() and 0xFFFF)
    }

    @Test
    fun `8 bit view writes without changing other bits`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create8BRegister(parent, 8)

        view.write(0xAB.toByte())

        assertEquals(0x1234AB78, parent.read())
    }

    @Test
    fun `16 bit view writes without changing other bits`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create16BRegister(parent, 0)

        view.write(0xABCD.toShort())

        assertEquals(0x1234ABCD, parent.read())
    }

    @Test
    fun `32 bit view writes full parent value`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create32BRegister(parent)

        view.write(-1)

        assertEquals(-1, parent.read())
    }

    @Test
    fun `view writing maximum byte preserves neighboring bits`() {
        val parent = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val view = ViewRegister.create8BRegister(parent, 24)

        view.write((-1).toByte())

        assertEquals(0xFF345678.toInt(), parent.read())
    }


    @Test
    fun `view writing negative byte preserves bit pattern`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        val view = ViewRegister.create8BRegister(parent, 0)

        view.write(Byte.MIN_VALUE)

        assertEquals(0x80, parent.read())
    }

    @Test
    fun `view writing negative word preserves bit pattern`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        val view = ViewRegister.create16BRegister(parent, 0)

        view.write(Short.MIN_VALUE)

        assertEquals(0x8000, parent.read())
    }

    @Test
    fun `view rejects negative offset`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        assertThrows(IllegalArgumentException::class.java) {
            ViewRegister.create8BRegister(parent, -1)
        }
    }

    @Test
    fun `view rejects offset exceeding parent`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        assertThrows(IllegalArgumentException::class.java) {
            ViewRegister.create8BRegister(parent, 32)
        }
    }

    @Test
    fun `view rejects partially overflowing range`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        assertThrows(IllegalArgumentException::class.java) {
            ViewRegister.create16BRegister(parent, 24)
        }
    }

    @Test
    fun `view rejects full width with nonzero offset`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        assertThrows(IllegalArgumentException::class.java) {
            ViewRegister.create32BRegister(parent, 1)
        }
    }

    @Test
    fun `view rejects larger width than parent`() {
        val parent = GeneralPurposeRegister.create8BRegister()

        assertThrows(IllegalArgumentException::class.java) {
            ViewRegister.create16BRegister(parent, 0)
        }
    }

    @Test
    fun `view can use independent 8 bit parent`() {
        val parent = GeneralPurposeRegister.create8BRegister(
            0x12
        )

        val view = ViewRegister.create8BRegister(parent, 0)

        view.write(0x34)

        assertEquals(0x34, parent.read().toInt())
    }

    @Test
    fun `view can use independent 16 bit parent`() {
        val parent = GeneralPurposeRegister.create16BRegister(
            0x1234
        )

        val view = ViewRegister.create16BRegister(parent, 0)

        view.write(0x5678)

        assertEquals(0x5678, parent.read().toInt())
    }

    @Test
    fun `view write returns true`() {
        val parent = GeneralPurposeRegister.create32BRegister()

        val view = ViewRegister.create8BRegister(parent, 0)

        assertTrue(view.write(42))
    }
}