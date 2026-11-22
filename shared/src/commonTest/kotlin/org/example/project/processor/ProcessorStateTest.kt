package org.example.project.processor

import junit.framework.TestCase.assertEquals
import org.example.project.components.processor.ProcessorState
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProcessorStateTest {

    @Test
    fun defaults() {
        val state = ProcessorState()
        assertEquals(0, state.eax)
        assertEquals(ProcessorState.DEFAULT_FLAGS, state.eflags)
        assertFalse(state.cf)
        assertFalse(state.zf)
    }

    @Test
    fun lowByteWriteKeepsOtherBits() {
        val state = ProcessorState(eax = -1)
        state.al = 0
        assertEquals(-256, state.eax)
    }

    @Test
    fun highByteWriteKeepsOtherBits() {
        val state = ProcessorState(eax = -1)
        state.ah = 0
        assertEquals(0xFFFF00FF.toInt(), state.eax)
    }

    @Test
    fun wordWriteKeepsHighHalf() {
        val state = ProcessorState(eax = -1)
        state.ax = 0
        assertEquals(-65536, state.eax)
    }

    @Test
    fun fullWriteChangesAllParts() {
        val state = ProcessorState()
        state.eax = 0x12345678
        assertEquals(0x5678.toShort(), state.ax)
        assertEquals(0x78.toByte(), state.al)
        assertEquals(0x56.toByte(), state.ah)
    }

    @Test
    fun readMasksEveryRegister() {
        val state = ProcessorState()
        for (register in Register.entries) {
            state.write(register, -1)
            val expected = when (register.width) {
                OperandSize.BYTE -> 255
                OperandSize.WORD -> 65535
                else -> -1
            }
            assertEquals(expected, state.read(register), register.name)
        }
    }

    @Test
    fun highBytesBelongToCorrectFullRegisters() {
        val state = ProcessorState()
        state.ah = 0x12
        state.ch = 0x34
        state.dh = 0x56
        state.bh = 0x78
        assertEquals(0x1200, state.eax)
        assertEquals(0x3400, state.ecx)
        assertEquals(0x5600, state.edx)
        assertEquals(0x7800, state.ebx)
    }

    @Test
    fun flagsAreIndependentBits() {
        val state = ProcessorState()
        state.cf = true
        state.zf = true
        state.sf = true
        state.of = true
        assertTrue(state.cf)
        assertTrue(state.zf)
        assertTrue(state.sf)
        assertTrue(state.of)
        state.cf = false
        assertFalse(state.cf)
        assertTrue(state.zf)
        assertEquals(
            ProcessorState.DEFAULT_FLAGS or ProcessorState.ZERO_FLAG or
                    ProcessorState.SIGN_FLAG or ProcessorState.OVERFLOW_FLAG,
            state.eflags
        )
    }

    @Test
    fun equalityUsesFullRegistersOnly() {
        val first = ProcessorState(eax = 0x12345678)
        val second = ProcessorState(eax = 0x12345678)
        assertEquals(first, second)
        assertEquals(first, second.copy())
        second.al = 0
        assertNotEquals(first, second)
        assertTrue(first.toString().contains("eax"))
    }

    @Test
    fun stackAndIndexRegistersHaveWordParts() {
        val state = ProcessorState(esp = -1, ebp = -1, esi = -1, edi = -1)
        state.sp = 0
        state.bp = 0
        state.si = 0
        state.di = 0
        assertEquals(-65536, state.esp)
        assertEquals(-65536, state.ebp)
        assertEquals(-65536, state.esi)
        assertEquals(-65536, state.edi)
    }
}