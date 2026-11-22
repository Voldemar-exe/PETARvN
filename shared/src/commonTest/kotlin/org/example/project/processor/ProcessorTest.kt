package org.example.project.processor

import junit.framework.TestCase.assertNotSame
import junit.framework.TestCase.assertSame
import org.example.project.components.compiler.Compiler
import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.memory.Memory
import org.example.project.components.processor.Processor
import org.example.project.components.processor.ProcessorState
import org.example.project.components.runtime.model.ExecutionResult
import org.example.project.components.runtime.model.RuntimeError
import org.example.project.components.translator.model.instruction.Register
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ProcessorTest {

    private class Harness(source: String, input: () -> String? = { null }) {
        val memory = Memory()
        val text = StringBuilder()
        val success: CompilationResult.Success =
            assertIs<CompilationResult.Success>(Compiler().compile(source, memory))
        val processor: Processor = Processor(memory, output = { text.append(it) }, input = input)

        init {
            processor.reset(success.entryPoint)
        }

        val state: ProcessorState get() = processor.state.value

        fun finish(limit: Int = 1000): ExecutionResult {
            var result: ExecutionResult = processor.step()
            var count = 1
            while (result is ExecutionResult.Executed && count < limit) {
                result = processor.step()
                count++
            }
            return result
        }
    }

    private fun halted(source: String): Harness {
        val harness = Harness(source)
        assertIs<ExecutionResult.Halted>(harness.finish())
        return harness
    }

    private fun fault(source: String, error: RuntimeError): ExecutionResult.Failed {
        val harness = Harness(source)
        val result = assertIs<ExecutionResult.Failed>(harness.finish())
        assertEquals(error, result.error)
        return result
    }

    @Test
    fun resetState() {
        val harness = Harness("main: ret")
        assertEquals(0, harness.state.eip)
        assertEquals(4096, harness.state.esp)
        assertEquals(0, harness.state.eax)
        assertEquals(ProcessorState.DEFAULT_FLAGS, harness.state.eflags)
        assertFalse(harness.processor.isHalted)
    }

    @Test
    fun movImmediateAndRegister() {
        val harness = halted("main:\nmov eax, 5\nmov ebx, eax\nret")
        assertEquals(5, harness.state.eax)
        assertEquals(5, harness.state.ebx)
    }

    @Test
    fun bytePartsAreWritable() {
        val harness = halted("main:\nmov eax, -1\nmov al, 0\nmov ah, 0\nret")
        assertEquals(-65536, harness.state.eax)
    }

    @Test
    fun wordPartIsWritable() {
        val harness = halted("main:\nmov eax, -1\nmov ax, 0\nret")
        assertEquals(-65536, harness.state.eax)
    }

    @Test
    fun highByteRegisters() {
        val harness = halted("main:\nmov ah, 0x12\nmov ch, 0x34\nmov dh, 0x56\nmov bh, 0x78\nret")
        assertEquals(0x1200, harness.state.eax)
        assertEquals(0x3400, harness.state.ecx)
        assertEquals(0x5600, harness.state.edx)
        assertEquals(0x7800, harness.state.ebx)
    }

    @Test
    fun byteReadIsZeroExtended() {
        val harness = halted("main:\nmov eax, -1\nmov bl, al\nret")
        assertEquals(255, harness.state.ebx)
    }

    @Test
    fun addSetsCarryAndZero() {
        val harness = halted("main:\nmov al, -1\nadd al, 1\nret")
        assertEquals(0, harness.state.read(Register.AL))
        assertTrue(harness.state.cf)
        assertTrue(harness.state.zf)
        assertFalse(harness.state.of)
        assertFalse(harness.state.sf)
    }

    @Test
    fun addSetsSignedOverflow() {
        val harness = halted("main:\nmov al, 127\nadd al, 1\nret")
        assertEquals(128, harness.state.read(Register.AL))
        assertTrue(harness.state.of)
        assertTrue(harness.state.sf)
        assertFalse(harness.state.cf)
    }

    @Test
    fun subSetsBorrow() {
        val harness = halted("main:\nmov al, 0\nsub al, 1\nret")
        assertEquals(255, harness.state.read(Register.AL))
        assertTrue(harness.state.cf)
        assertTrue(harness.state.sf)
        assertFalse(harness.state.of)
    }

    @Test
    fun wordAndDwordArithmetic() {
        val harness = halted("main:\nmov ax, -1\nadd ax, 1\nmov edx, 0\nsub edx, 1\nret")
        assertEquals(0, harness.state.read(Register.AX))
        assertEquals(-1, harness.state.edx)
        assertTrue(harness.state.cf)
    }

    @Test
    fun cmpKeepsOperands() {
        val harness = halted("main:\nmov eax, 5\ncmp eax, 5\nret")
        assertEquals(5, harness.state.eax)
        assertTrue(harness.state.zf)
        assertFalse(harness.state.cf)
    }

    @Test
    fun adcUsesCarry() {
        val harness = halted("main:\nmov al, -1\nadd al, 1\nmov bl, 0\nadc bl, 0\nret")
        assertEquals(1, harness.state.read(Register.BL))
    }

    @Test
    fun sbbUsesBorrow() {
        val harness = halted("main:\nmov al, 0\nsub al, 1\nmov bl, 5\nsbb bl, 0\nret")
        assertEquals(4, harness.state.read(Register.BL))
    }

    @Test
    fun incKeepsCarry() {
        val harness = halted("main:\nmov al, -1\nadd al, 1\ninc bl\nret")
        assertEquals(1, harness.state.read(Register.BL))
        assertTrue(harness.state.cf)
        assertFalse(harness.state.zf)
    }

    @Test
    fun decKeepsCarryAndSetsZero() {
        val harness = halted("main:\nmov al, -1\nadd al, 1\nmov bl, 1\ndec bl\nret")
        assertEquals(0, harness.state.read(Register.BL))
        assertTrue(harness.state.cf)
        assertTrue(harness.state.zf)
    }

    @Test
    fun logicClearsCarryAndOverflow() {
        val harness =
            halted("main:\nmov al, -1\nadd al, 1\nand eax, 0xFF\nor eax, 0\nxor eax, 0\nret")
        assertFalse(harness.state.cf)
        assertFalse(harness.state.of)
        assertTrue(harness.state.zf)
    }

    @Test
    fun notKeepsFlags() {
        val harness = halted("main:\nxor eax, eax\nnot eax\nret")
        assertEquals(-1, harness.state.eax)
        assertTrue(harness.state.zf)
    }

    @Test
    fun shiftLeftByte() {
        val harness = halted("main:\nmov al, 1\nsll al, 7\nret")
        assertEquals(128, harness.state.read(Register.AL))
        assertFalse(harness.state.cf)
        assertTrue(harness.state.sf)
    }

    @Test
    fun shiftRightByte() {
        val harness = halted("main:\nmov al, 3\nslr al, 1\nret")
        assertEquals(1, harness.state.read(Register.AL))
        assertTrue(harness.state.cf)
        assertFalse(harness.state.of)
    }

    @Test
    fun shiftRightIsLogical() {
        val harness = halted("main:\nmov eax, -1\nslr eax, 1\nret")
        assertEquals(2147483647, harness.state.eax)
        assertTrue(harness.state.cf)
        assertTrue(harness.state.of)
    }

    @Test
    fun shiftLeftDwordCarry() {
        val harness = halted("main:\nmov eax, -1\nsll eax, 1\nret")
        assertEquals(-2, harness.state.eax)
        assertTrue(harness.state.cf)
        assertFalse(harness.state.of)
    }

    @Test
    fun shiftByClRegister() {
        val harness = halted("main:\nmov eax, 1\nmov cl, 4\nsll eax, cl\nret")
        assertEquals(16, harness.state.eax)
    }

    @Test
    fun shiftCountIsMasked() {
        val harness = halted("main:\nmov eax, 7\nmov cl, 32\nsll eax, cl\nret")
        assertEquals(7, harness.state.eax)
    }

    @Test
    fun shiftBeyondWidthZeroesResult() {
        val harness = halted("main:\nmov al, -1\nsll al, 20\nret")
        assertEquals(0, harness.state.read(Register.AL))
        assertTrue(harness.state.zf)
        assertFalse(harness.state.cf)
    }

    @Test
    fun zeroShiftKeepsFlags() {
        val harness = halted("main:\nmov al, -1\nadd al, 1\nsll eax, 0\nslr eax, 0\nret")
        assertTrue(harness.state.cf)
        assertTrue(harness.state.zf)
    }

    @Test
    fun mulByte() {
        val harness = halted("main:\nmov al, 200\nmov bl, 3\nmul bl\nret")
        assertEquals(88, harness.state.read(Register.AL))
        assertEquals(2, harness.state.read(Register.AH))
        assertTrue(harness.state.cf)
    }

    @Test
    fun mulWord() {
        val harness = halted("main:\nmov ax, 1000\nmov bx, 1000\nmul bx\nret")
        assertEquals(16960, harness.state.read(Register.AX))
        assertEquals(15, harness.state.read(Register.DX))
        assertTrue(harness.state.cf)
    }

    @Test
    fun mulDword() {
        val harness = halted("main:\nmov eax, -1\nmov ebx, 2\nmul ebx\nret")
        assertEquals(-2, harness.state.eax)
        assertEquals(1, harness.state.edx)
        assertTrue(harness.state.of)
    }

    @Test
    fun mulWithoutHighPartClearsCarry() {
        val harness = halted("main:\nmov eax, 3\nmov ebx, 4\nmul ebx\nret")
        assertEquals(12, harness.state.eax)
        assertEquals(0, harness.state.edx)
        assertFalse(harness.state.cf)
    }

    @Test
    fun divByte() {
        val harness = halted("main:\nmov ax, 1000\nmov bl, 7\ndiv bl\nret")
        assertEquals(142, harness.state.read(Register.AL))
        assertEquals(6, harness.state.read(Register.AH))
    }

    @Test
    fun divWord() {
        val harness = halted("main:\nmov dx, 1\nmov ax, 0\nmov bx, 3\ndiv bx\nret")
        assertEquals(21845, harness.state.read(Register.AX))
        assertEquals(1, harness.state.read(Register.DX))
    }

    @Test
    fun divDword() {
        val harness = halted("main:\nmov eax, 100\nmov edx, 0\nmov ebx, 7\ndiv ebx\nret")
        assertEquals(14, harness.state.eax)
        assertEquals(2, harness.state.edx)
    }

    @Test
    fun divisionByZero() {
        fault("main:\nmov eax, 10\nmov ebx, 0\ndiv ebx\nret", RuntimeError.DIVISION_BY_ZERO)
    }

    @Test
    fun divisionOverflowDword() {
        fault(
            "main:\nmov edx, 1\nmov eax, 0\nmov ebx, 1\ndiv ebx\nret",
            RuntimeError.DIVISION_OVERFLOW
        )
    }

    @Test
    fun divisionOverflowByte() {
        fault("main:\nmov ax, 1000\nmov bl, 1\ndiv bl\nret", RuntimeError.DIVISION_OVERFLOW)
    }

    @Test
    fun divisionOverflowWord() {
        fault("main:\nmov dx, 1\nmov ax, 0\nmov bx, 1\ndiv bx\nret", RuntimeError.DIVISION_OVERFLOW)
    }

    @Test
    fun directMemoryRoundTrip() {
        val harness = halted(
            "section .data\nv dd 7\nsection .text\nmain:\nmov eax, [v]\nmov ebx, 9\nmov [v], ebx\nmov ecx, [v]\nret"
        )
        assertEquals(7, harness.state.eax)
        assertEquals(9, harness.state.ecx)
        assertEquals(9, harness.memory[harness.success.symbols["v"]!! / 4])
    }

    @Test
    fun indirectMemoryLoop() {
        val source = "section .data\narr dd 1, 2, 3, 4\nn dd 4\nsection .text\nmain:\n" +
                "mov ebx, arr\nmov ecx, [n]\nxor eax, eax\n" +
                "loop: mov edx, [ebx]\nadd eax, edx\nadd ebx, 4\ndec ecx\njnz loop\nret"
        val harness = halted(source)
        assertEquals(10, harness.state.eax)
        assertEquals(0, harness.state.ecx)
    }

    @Test
    fun byteStoreMergesWord() {
        val harness = halted(
            "section .data\nv dd -1\nsection .text\nmain:\nmov al, 0\nmov [v], al\nmov eax, [v]\nret"
        )
        assertEquals(-256, harness.state.eax)
    }

    @Test
    fun wordStoreMergesWord() {
        val harness = halted(
            "section .data\nv dd -1\nsection .text\nmain:\nmov ax, 0\nmov [v], ax\nmov eax, [v]\nret"
        )
        assertEquals(-65536, harness.state.eax)
    }

    @Test
    fun byteAndWordLoads() {
        val harness = halted(
            "section .data\nv dd -1\nsection .text\nmain:\nmov al, [v]\nmov cx, [v]\nmov ebx, v\nmov dl, [ebx]\nret"
        )
        assertEquals(255, harness.state.read(Register.AL))
        assertEquals(65535, harness.state.read(Register.CX))
        assertEquals(255, harness.state.read(Register.DL))
    }

    @Test
    fun exchangeRegistersAndMemory() {
        val harness = halted(
            "section .data\nv dd 7\nsection .text\nmain:\nmov eax, 9\nmov ebx, 1\n" +
                    "xchg eax, ebx\nxchg eax, [v]\nmov ecx, [v]\nret"
        )
        assertEquals(7, harness.state.eax)
        assertEquals(9, harness.state.ebx)
        assertEquals(1, harness.state.ecx)
    }

    @Test
    fun exchangeWithIndirectAddress() {
        val harness = halted(
            "section .data\nv dd 7\nsection .text\nmain:\nmov ebx, v\nmov eax, 9\nxchg [ebx], eax\nmov edx, [ebx]\nret"
        )
        assertEquals(7, harness.state.eax)
        assertEquals(9, harness.state.edx)
    }

    @Test
    fun unalignedAddress() {
        fault("main:\nmov ebx, 5\nmov eax, [ebx]\nret", RuntimeError.INVALID_ADDRESS)
    }

    @Test
    fun addressBeyondMemory() {
        fault("main:\nmov ebx, 4096\nmov eax, [ebx]\nret", RuntimeError.INVALID_ADDRESS)
    }

    @Test
    fun negativeAddress() {
        fault("main:\nmov ebx, -4\nmov eax, [ebx]\nret", RuntimeError.INVALID_ADDRESS)
    }

    @Test
    fun unalignedStore() {
        fault("main:\nmov ebx, 6\nmov [ebx], eax\nret", RuntimeError.INVALID_ADDRESS)
    }

    @Test
    fun unknownOpcodeWord() {
        val harness = Harness("main: ret")
        harness.memory[0] = 0
        harness.processor.reset(0)
        val result = assertIs<ExecutionResult.Failed>(harness.processor.step())
        assertEquals(RuntimeError.INVALID_OPCODE, result.error)
        assertTrue(harness.processor.isHalted)
    }

    @Test
    fun inconsistentInstructionWord() {
        val harness = Harness("main: ret")
        harness.memory[0] = 0x0DE00000
        harness.processor.reset(0)
        assertEquals(
            RuntimeError.INVALID_OPCODE,
            assertIs<ExecutionResult.Failed>(harness.processor.step()).error
        )
    }

    @Test
    fun fallthroughIntoEmptyMemory() {
        val harness = Harness("main:\nmov eax, 1")
        assertIs<ExecutionResult.Executed>(harness.processor.step())
        assertEquals(
            RuntimeError.INVALID_OPCODE,
            assertIs<ExecutionResult.Failed>(harness.processor.step()).error
        )
    }

    @Test
    fun misalignedInstructionPointer() {
        val harness = Harness("main:\nmov eax, 1\nret")
        harness.processor.setInstructionPointer(2)
        assertEquals(2, harness.state.eip)
        assertEquals(
            RuntimeError.INVALID_ADDRESS,
            assertIs<ExecutionResult.Failed>(harness.processor.step()).error
        )
    }

    @Test
    fun instructionPointerBeyondMemory() {
        val harness = Harness("main: ret")
        harness.processor.setInstructionPointer(8192)
        assertEquals(
            RuntimeError.INVALID_ADDRESS,
            assertIs<ExecutionResult.Failed>(harness.processor.step()).error
        )
    }

    @Test
    fun unconditionalJump() {
        val harness = halted("main:\njmp fin\nmov eax, 7\nfin: ret")
        assertEquals(0, harness.state.eax)
    }

    @Test
    fun zeroJumpBothWays() {
        assertEquals(0, halted("main:\nxor eax, eax\njz fin\nmov ebx, 7\nfin: ret").state.ebx)
        assertEquals(7, halted("main:\nmov eax, 1\njz fin\nmov ebx, 7\nfin: ret").state.ebx)
    }

    @Test
    fun notZeroJumpLoop() {
        val harness = halted("main:\nmov ecx, 3\nloop: dec ecx\njnz loop\nret")
        assertEquals(0, harness.state.ecx)
    }

    @Test
    fun signedLessJump() {
        assertEquals(
            0,
            halted("main:\nmov eax, -69\ncmp eax, 0\njl fin\nmov ebx, 1\nfin: ret").state.ebx
        )
        assertEquals(
            1,
            halted("main:\nmov eax, 69\ncmp eax, 0\njl fin\nmov ebx, 1\nfin: ret").state.ebx
        )
    }

    @Test
    fun signedGreaterJump() {
        assertEquals(
            0,
            halted("main:\nmov eax, 10\ncmp eax, 5\njg fin\nmov ebx, 1\nfin: ret").state.ebx
        )
        assertEquals(
            1,
            halted("main:\nmov eax, 5\ncmp eax, 10\njg fin\nmov ebx, 1\nfin: ret").state.ebx
        )
    }

    @Test
    fun carryJumps() {
        assertEquals(
            0,
            halted("main:\nmov al, -1\nadd al, 1\njc fin\nmov ebx, 1\nfin: ret").state.ebx
        )
        assertEquals(
            0,
            halted("main:\nmov al, 1\nadd al, 1\njnc fin\nmov ebx, 1\nfin: ret").state.ebx
        )
        assertEquals(
            1,
            halted("main:\nmov al, 1\nadd al, 1\njc fin\nmov ebx, 1\nfin: ret").state.ebx
        )
    }

    @Test
    fun printSignedValues() {
        val harness = Harness("main:\nPRINT_DEC 4, -5\nPRINT_DEC 1, -5\nPRINT_DEC 2, -2\nret")
        harness.finish()
        assertEquals("-5-5-2", harness.text.toString())
    }

    @Test
    fun printUnsignedValues() {
        val harness =
            Harness("main:\nmov eax, -1\nPRINT_UDEC 4, eax\nPRINT_UDEC 1, 255\nPRINT_UDEC 2, -1\nret")
        harness.finish()
        assertEquals("429496729525565535", harness.text.toString())
    }

    @Test
    fun printCharAndNewline() {
        val harness = Harness("main:\nPRINT_CHAR 'A'\nmov al, 66\nPRINT_CHAR al\nNEWLINE\nret")
        harness.finish()
        assertEquals("AB\n", harness.text.toString())
    }

    @Test
    fun printMemoryValue() {
        val harness =
            Harness("section .data\nv dd -7\nsection .text\nmain:\nPRINT_DEC 4, [v]\nPRINT_UDEC 2, [v]\nret")
        harness.finish()
        assertEquals("-765529", harness.text.toString())
    }

    @Test
    fun printStringDirectAndIndirect() {
        val harness = Harness(
            "section .data\ns db \"hi\", 0\nsection .text\nmain:\nPRINT_STRING s\nmov ebx, s\nPRINT_STRING [ebx]\nret"
        )
        harness.finish()
        assertEquals("hihi", harness.text.toString())
    }

    @Test
    fun printStringStopsAtMemoryEnd() {
        val harness = Harness("main:\nmov ebx, 4092\nPRINT_STRING [ebx]\nret")
        harness.memory[1023] = 0x41414141
        assertEquals(
            RuntimeError.INVALID_ADDRESS,
            assertIs<ExecutionResult.Failed>(harness.finish()).error
        )
        assertEquals("AAAA", harness.text.toString())
    }

    @Test
    fun inputIntoRegisterAndMemory() {
        val values = listOf("42", "-7", "Z").iterator()
        val harness = Harness(
            "section .data\nv dd 0\nsection .text\nmain:\nGET_DEC 4, eax\nGET_DEC 4, [v]\n" +
                    "GET_CHAR bl\nmov ecx, [v]\nret"
        ) { values.next() }
        assertIs<ExecutionResult.Halted>(harness.finish())
        assertEquals(42, harness.state.eax)
        assertEquals(-7, harness.state.ecx)
        assertEquals(90, harness.state.read(Register.BL))
    }

    @Test
    fun unsignedInputBoundaries() {
        val harness = Harness("main:\nGET_UDEC 1, al\nret") { "255" }
        harness.finish()
        assertEquals(255, harness.state.read(Register.AL))
        val overflow = Harness("main:\nGET_UDEC 1, al\nret") { "256" }
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(overflow.finish()).error
        )
        val negative = Harness("main:\nGET_UDEC 1, al\nret") { "-1" }
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(negative.finish()).error
        )
    }

    @Test
    fun signedInputBoundaries() {
        val harness = Harness("main:\nGET_DEC 1, al\nret") { "-128" }
        harness.finish()
        assertEquals(128, harness.state.read(Register.AL))
        val overflow = Harness("main:\nGET_DEC 1, al\nret") { "128" }
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(overflow.finish()).error
        )
    }

    @Test
    fun missingAndMalformedInput() {
        val absent = Harness("main:\nGET_DEC 4, eax\nret")
        assertEquals(
            RuntimeError.INPUT_UNAVAILABLE,
            assertIs<ExecutionResult.Failed>(absent.finish()).error
        )
        val malformed = Harness("main:\nGET_DEC 4, eax\nret") { "abc" }
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(malformed.finish()).error
        )
        val emptyChar = Harness("main:\nGET_CHAR al\nret") { "" }
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(emptyChar.finish()).error
        )
    }

    @Test
    fun stepAfterHalt() {
        val harness = Harness("main: ret")
        assertIs<ExecutionResult.Halted>(harness.processor.step())
        assertIs<ExecutionResult.Halted>(harness.processor.step())
    }

    @Test
    fun hltInstruction() {
        val harness = Harness("main: hlt")
        assertIs<ExecutionResult.Halted>(harness.finish())
    }

    @Test
    fun stateFlowPublishesOnlyChanges() {
        val harness = Harness("main: ret")
        val before = harness.processor.state.value
        assertTrue(harness.processor.writeRegister("eax", 0))
        assertSame(before, harness.processor.state.value)
        assertTrue(harness.processor.writeRegister("eax", 1))
        assertNotSame(before, harness.processor.state.value)
        assertEquals(1, harness.state.eax)
        assertEquals(0, before.eax)
    }

    @Test
    fun snapshotDoesNotChangeWithProcessor() {
        val harness = Harness("main:\nmov eax, 5\nret")
        val snapshot = harness.state
        harness.processor.step()
        assertEquals(0, snapshot.eax)
        assertEquals(0, snapshot.eip)
        assertEquals(5, harness.state.eax)
        assertEquals(4, harness.state.eip)
    }

    @Test
    fun registerWriteValidation() {
        val harness = Harness("main: ret")
        assertTrue(harness.processor.writeRegister("eax", 4294967295L))
        assertEquals(-1, harness.state.eax)
        assertFalse(harness.processor.writeRegister("eax", 4294967296L))
        assertFalse(harness.processor.writeRegister("eax", -2147483649L))
        assertTrue(harness.processor.writeRegister("AL", 255))
        assertFalse(harness.processor.writeRegister("al", 256))
        assertTrue(harness.processor.writeRegister("ax", -32768))
        assertEquals(0x8000, harness.state.read(Register.AX))
        assertFalse(harness.processor.writeRegister("r15", 1))
        assertFalse(harness.processor.writeRegister("eip", 0))
    }

    @Test
    fun referenceMaxProgram() {
        val source = "section .data\n" +
                "test_data dd 6, 32, 25, -69, 'Z', -10, 100, -255, 255, 1024\nsize dd 10\n" +
                "section .text\nmain:\nmov ebp, esp\nxor eax, eax\nxor ebx, ebx\nxor ecx, ecx\nxor edx, edx\n" +
                "mov ebx, test_data\nmov ecx, [size]\n" +
                "loop: mov edx, [ebx]\nadd ebx, 4\ncmp edx, eax\njl less\nmov eax, edx\n" +
                "less: dec ecx\njnz loop\nPRINT_DEC 4, eax\nret"
        val harness = halted(source)
        assertEquals(1024, harness.state.eax)
        assertEquals("1024", harness.text.toString())
        assertEquals(4096, harness.state.ebp)
    }

    @Test
    fun signedInputRejectsUnsignedRange() {
        val word = Harness("main:\nGET_DEC 2, ax\nret", { "32768" })
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(word.finish()).error
        )
        val dword = Harness("main:\nGET_DEC 4, eax\nret", { "2147483648" })
        assertEquals(
            RuntimeError.INPUT_INVALID,
            assertIs<ExecutionResult.Failed>(dword.finish()).error
        )
        val limit = Harness("main:\nGET_DEC 4, eax\nret", { "2147483647" })
        assertIs<ExecutionResult.Halted>(limit.finish())
        assertEquals(2147483647, limit.state.eax)
    }

    @Test
    fun unsignedInputAcceptsFullRange() {
        val harness = Harness("main:\nGET_UDEC 4, eax\nret", { "4294967295" })
        assertIs<ExecutionResult.Halted>(harness.finish())
        assertEquals(-1, harness.state.eax)
    }

    @Test
    fun multiplyAndDivideUseSingleOperand() {
        val mul = Harness("main:\nmov eax, 6\nmul eax\nret")
        assertIs<ExecutionResult.Halted>(mul.finish())
        assertEquals(36, mul.state.eax)
        val div = Harness("main:\nmov eax, 36\nmov ebx, 6\ndiv ebx\nret")
        assertIs<ExecutionResult.Halted>(div.finish())
        assertEquals(6, div.state.eax)
        assertEquals(0, div.state.edx)
    }
}