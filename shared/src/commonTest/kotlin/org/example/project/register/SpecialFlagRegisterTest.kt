package org.example.project.register

import org.example.project.components.processor.registers.SpecialFlagRegister
import org.example.project.components.processor.utils.Flag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpecialFlagRegisterTest {

    @Test
    fun `default initialization preserves reserved bit`() {
        val flags = SpecialFlagRegister()

        assertEquals(0x2, flags.read())
    }

    @Test
    fun `initialization removes unsupported bits`() {
        val flags = SpecialFlagRegister(-1)

        assertEquals(0xFD7, flags.read())
    }

    @Test
    fun `write preserves only modeled flags`() {
        val flags = SpecialFlagRegister()

        assertTrue(flags.write(-1))

        assertEquals(0xFD7, flags.read())
    }

    @Test
    fun `write clears all modeled flags`() {
        val flags = SpecialFlagRegister(-1)

        flags.write(0)

        assertEquals(0x2, flags.read())
    }

    @Test
    fun `all flags are initially false`() {
        val flags = SpecialFlagRegister()

        for (flag in Flag.entries) {
            assertFalse(flags[flag])
        }
    }

    @Test
    fun `every flag can be independently enabled`() {
        for (flag in Flag.entries) {
            val flags = SpecialFlagRegister()

            flags[flag] = true

            assertTrue(
                flags[flag],
                "$flag must be enabled"
            )

            assertEquals(
                0x2 or (1 shl flag.bit),
                flags.read()
            )
        }
    }

    @Test
    fun `every flag can be independently disabled`() {
        for (flag in Flag.entries) {
            val flags = SpecialFlagRegister(-1)

            flags[flag] = false

            assertFalse(
                flags[flag],
                "$flag must be disabled"
            )
        }
    }

    @Test
    fun `setting every flag preserves all flags`() {
        val flags = SpecialFlagRegister()

        for (flag in Flag.entries) {
            flags[flag] = true
        }

        assertEquals(0xFD7, flags.read())

        for (flag in Flag.entries) {
            assertTrue(flags[flag])
        }
    }

    @Test
    fun `clearing every flag preserves reserved bit`() {
        val flags = SpecialFlagRegister(-1)

        for (flag in Flag.entries) {
            flags[flag] = false
        }

        assertEquals(0x2, flags.read())
    }

    @Test
    fun `changing one flag does not affect other flags`() {
        val flags = SpecialFlagRegister()

        flags[Flag.CF] = true
        flags[Flag.ZF] = true

        flags[Flag.CF] = false

        assertFalse(flags[Flag.CF])
        assertTrue(flags[Flag.ZF])
    }

    @Test
    fun `reserved bit cannot be cleared`() {
        val flags = SpecialFlagRegister(0)

        flags.write(0)
        flags[Flag.CF] = true

        assertEquals(0x3, flags.read())
    }

    @Test
    fun `unsupported high bits cannot be set`() {
        val flags = SpecialFlagRegister()

        flags.write(-1)

        assertEquals(0, flags.read() and 0xFFFFF000.toInt())
        assertEquals(0xFD7, flags.read())
    }

    @Test
    fun `repeated flag updates preserve latest state`() {
        val flags = SpecialFlagRegister()

        flags[Flag.CF] = true
        flags[Flag.CF] = false
        flags[Flag.CF] = true

        assertTrue(flags[Flag.CF])
        assertEquals(0x3, flags.read())
    }
}
