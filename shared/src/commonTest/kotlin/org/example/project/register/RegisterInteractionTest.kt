package org.example.project.register

import org.example.project.components.processor.registers.GeneralPurposeRegister
import org.example.project.components.processor.registers.ViewRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class RegisterInteractionTest {

    @Test
    fun `EAX AX AH and AL share the same storage`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val ax = ViewRegister.create16BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)
        val al = ViewRegister.create8BRegister(eax, 0)

        assertEquals(0x11223344, eax.read())
        assertEquals(0x3344, ax.read().toInt() and 0xFFFF)
        assertEquals(0x33, ah.read().toInt() and 0xFF)
        assertEquals(0x44, al.read().toInt() and 0xFF)
    }

    @Test
    fun `writing AL updates AX and EAX`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val ax = ViewRegister.create16BRegister(eax, 0)
        val al = ViewRegister.create8BRegister(eax, 0)

        al.write(0xAA.toByte())

        assertEquals(0x112233AA, eax.read())
        assertEquals(0x33AA, ax.read().toInt() and 0xFFFF)
    }

    @Test
    fun `writing AH updates AX and EAX`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val ax = ViewRegister.create16BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)

        ah.write(0xBB.toByte())

        assertEquals(0x1122BB44, eax.read())
        assertEquals(0xBB44, ax.read().toInt() and 0xFFFF)
    }

    @Test
    fun `writing AX preserves upper half of EAX`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val ax = ViewRegister.create16BRegister(eax, 0)

        ax.write(0xAABB.toShort())

        assertEquals(0x1122AABB, eax.read())
    }

    @Test
    fun `writing EAX updates all existing views`() {
        val eax = GeneralPurposeRegister.create32BRegister()

        val ax = ViewRegister.create16BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)
        val al = ViewRegister.create8BRegister(eax, 0)

        eax.write(0xAABBCCDD.toInt())

        assertEquals(0xCCDD, ax.read().toInt() and 0xFFFF)
        assertEquals(0xCC, ah.read().toInt() and 0xFF)
        assertEquals(0xDD, al.read().toInt() and 0xFF)
    }

    @Test
    fun `writing one view does not change adjacent views`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val al = ViewRegister.create8BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)
        val upper = ViewRegister.create16BRegister(eax, 16)

        al.write(0xAA.toByte())

        assertEquals(0xAA, al.read().toInt() and 0xFF)
        assertEquals(0x33, ah.read().toInt() and 0xFF)
        assertEquals(0x1122, upper.read().toInt() and 0xFFFF)
    }

    @Test
    fun `multiple writes to overlapping views preserve latest state`() {
        val eax = GeneralPurposeRegister.create32BRegister()

        val ax = ViewRegister.create16BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)
        val al = ViewRegister.create8BRegister(eax, 0)

        ax.write(0x1234)
        ah.write(0xAB.toByte())
        al.write(0xCD.toByte())

        assertEquals(0xABCD, eax.read())
        assertEquals(0xABCD, ax.read().toInt() and 0xFFFF)
    }

    @Test
    fun `view remains synchronized after parent receives maximum value`() {
        val eax = GeneralPurposeRegister.create32BRegister()

        val ax = ViewRegister.create16BRegister(eax, 0)
        val ah = ViewRegister.create8BRegister(eax, 8)

        eax.write(-1)

        assertEquals(0xFFFF, ax.read().toInt() and 0xFFFF)
        assertEquals(0xFF, ah.read().toInt() and 0xFF)
    }

    @Test
    fun `parent remains synchronized after negative view value`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x12345678
        )

        val ax = ViewRegister.create16BRegister(eax, 0)

        ax.write(Short.MIN_VALUE)

        assertEquals(0x12348000, eax.read())
    }

    @Test
    fun `independent parent registers do not affect each other`() {
        val eax = GeneralPurposeRegister.create32BRegister(
            0x11223344
        )

        val ebx = GeneralPurposeRegister.create32BRegister(
            0x55667788
        )

        val al = ViewRegister.create8BRegister(eax, 0)
        val bl = ViewRegister.create8BRegister(ebx, 0)

        al.write(0xAA.toByte())

        assertEquals(0x112233AA, eax.read())
        assertEquals(0x55667788, ebx.read())

        bl.write(0xBB.toByte())

        assertEquals(0x112233AA, eax.read())
        assertEquals(0x556677BB, ebx.read())
    }
}
