package org.example.project.register

import org.example.project.components.processor.registers.GeneralPurposeRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue


class GeneralPurposeRegisterTest {

    @Test
    fun `8 bit register initialization`() {
        val register = GeneralPurposeRegister.create8BRegister()

        assertEquals(8, register.width)
        assertEquals(0.toByte(), register.read())
    }

    @Test
    fun `16 bit register initialization`() {
        val register = GeneralPurposeRegister.create16BRegister()

        assertEquals(16, register.width)
        assertEquals(0.toShort(), register.read())
    }

    @Test
    fun `32 bit register initialization`() {
        val register = GeneralPurposeRegister.create32BRegister()

        assertEquals(32, register.width)
        assertEquals(0, register.read())
    }

    @Test
    fun `8 bit register keeps maximum value`() {
        val register = GeneralPurposeRegister.create8BRegister(
            Byte.MAX_VALUE
        )

        register.write((-1).toByte())

        assertEquals((-1).toByte(), register.read())
        assertEquals(0xFF, register.bits)
    }

    @Test
    fun `16 bit register keeps maximum value`() {
        val register = GeneralPurposeRegister.create16BRegister(
            Short.MAX_VALUE
        )

        register.write((-1).toShort())

        assertEquals((-1).toShort(), register.read())
        assertEquals(0xFFFF, register.bits)
    }

    @Test
    fun `32 bit register keeps maximum value`() {
        val register = GeneralPurposeRegister.create32BRegister(
            Int.MAX_VALUE
        )

        register.write(Int.MIN_VALUE)

        assertEquals(Int.MIN_VALUE, register.read())
        assertEquals(Int.MIN_VALUE, register.bits)
    }

    @Test
    fun `8 bit register masks excessive initial value`() {
        val register = GeneralPurposeRegister.create8BRegister(
            0x7F.toByte()
        )

        register.write(0x1234.toByte())

        assertEquals(0x34, register.bits)
    }

    @Test
    fun `16 bit register masks excessive initial value`() {
        val register = GeneralPurposeRegister.create16BRegister(
            0x1234.toShort()
        )

        register.write(0x12345678.toShort())

        assertEquals(0x5678, register.bits)
    }

    @Test
    fun `32 bit register preserves negative value`() {
        val register = GeneralPurposeRegister.create32BRegister()

        register.write(-1)

        assertEquals(-1, register.read())
        assertEquals(-1, register.bits)
    }

    @Test
    fun `8 bit register preserves negative values`() {
        val register = GeneralPurposeRegister.create8BRegister()

        register.write(Byte.MIN_VALUE)

        assertEquals(Byte.MIN_VALUE, register.read())
        assertEquals(0x80, register.bits)
    }

    @Test
    fun `16 bit register preserves negative values`() {
        val register = GeneralPurposeRegister.create16BRegister()

        register.write(Short.MIN_VALUE)

        assertEquals(Short.MIN_VALUE, register.read())
        assertEquals(0x8000, register.bits)
    }

    @Test
    fun `write returns true`() {
        val register = GeneralPurposeRegister.create32BRegister()

        assertTrue(register.write(123456789))
    }

    @Test
    fun `independent registers do not share state`() {
        val eax = GeneralPurposeRegister.create32BRegister()
        val ebx = GeneralPurposeRegister.create32BRegister()

        eax.write(0x12345678)

        assertEquals(0x12345678, eax.read())
        assertEquals(0, ebx.read())
    }

    @Test
    fun `register can be overwritten repeatedly`() {
        val register = GeneralPurposeRegister.create32BRegister()

        register.write(100)
        register.write(200)
        register.write(300)

        assertEquals(300, register.read())
    }
}
