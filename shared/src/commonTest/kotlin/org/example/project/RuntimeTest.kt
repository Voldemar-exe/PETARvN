package org.example.project

import junit.framework.TestCase.assertFalse
import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.runtime.model.LogLevel
import org.example.project.components.runtime.model.RuntimeError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.example.project.components.runtime.Runtime
import org.example.project.components.runtime.model.ExecutionResult
import org.example.project.components.translator.model.instruction.Opcode

class RuntimeTest {

    private val maxProgram = """
        %include "io.inc"
        section .data
            test_data dd 6, 32, 25, -69, 'Z', -10, 100, -255, 255, 1024
            size dd 10
        section .text
        global main
        main:
            mov ebp, esp
            xor eax, eax
            xor ebx, ebx
            xor ecx, ecx
            xor edx, edx
            mov ebx, test_data
            mov ecx, [size]
        LOOP:
            mov edx, [ebx]
            add ebx, 4
            cmp edx, eax
            jl LESS
            mov eax, edx
        LESS:
            dec ecx
            jnz LOOP
            PRINT_DEC 4, eax
            ret
    """.trimIndent()

    private val dotProductProgram = """
        section .data
        a dd 1, 2, 3, 4, 5, 6
        b dd 7, 8, 9, 10, 11, 12
        n dd 6
        section .text
        main:
            xor esi, esi
            xor edi, edi
            mov ebx, a
            mov ebp, b
            mov ecx, [n]
        LOOP:
            mov eax, [ebx]
            mov edx, [ebp]
            mul edx
            add esi, eax
            adc edi, edx
            add ebx, 4
            add ebp, 4
            dec ecx
            jnz LOOP
            PRINT_UDEC 4, esi
            ret
    """.trimIndent()

    private val loopSource = listOf(
        "section .data", "arr dd 1, 2, 3", "n dd 3", "section .text", "main:",
        "mov ebx, arr", "mov ecx, [n]", "loop: mov eax, [ebx]", "add ebx, 4",
        "dec ecx", "jnz loop", "ret"
    ).joinToString("\n")

    @Test
    fun assembleSuccess() {
        val runtime = Runtime()
        val result = assertIs<CompilationResult.Success>(runtime.assemble("main:\nmov eax, 1\nret"))
        assertEquals(2, result.instructionCount)
        assertEquals(0, runtime.registers.value.eip)
        assertEquals(4096, runtime.registers.value.esp)
        assertTrue(runtime.logs.value.any { it.message.contains("успешно") })
    }

    @Test
    fun assembleFailureIsLogged() {
        val runtime = Runtime()
        assertIs<CompilationResult.Failure>(runtime.assemble("foo eax"))
        assertTrue(runtime.logs.value.any { it.level == LogLevel.ERROR })
        assertEquals(
            RuntimeError.PROGRAM_NOT_LOADED,
            assertIs<ExecutionResult.Failed>(runtime.run()).error
        )
    }

    @Test
    fun runReturnsProgramOutput() {
        val runtime = Runtime()
        runtime.assemble(maxProgram)
        val result = assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals("1024", result.output)
        assertEquals("1024", runtime.output.value)
        assertTrue(result.steps > 50)
        assertEquals(1024, runtime.registers.value.eax)
    }

    @Test
    fun runDotProductWithLongArithmetic() {
        val runtime = Runtime()
        runtime.assemble(dotProductProgram)
        val result = assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals("217", result.output)
        assertEquals(217, runtime.registers.value.esi)
        assertEquals(0, runtime.registers.value.edi)
    }

    @Test
    fun operationsWithoutProgram() {
        val runtime = Runtime()
        assertEquals(
            RuntimeError.PROGRAM_NOT_LOADED,
            assertIs<ExecutionResult.Failed>(runtime.run()).error
        )
        assertEquals(
            RuntimeError.PROGRAM_NOT_LOADED,
            assertIs<ExecutionResult.Failed>(runtime.continueExecution()).error
        )
        assertEquals(
            RuntimeError.PROGRAM_NOT_LOADED,
            assertIs<ExecutionResult.Failed>(runtime.step()).error
        )
        assertFalse(runtime.reset())
        assertFalse(runtime.addBreakpoint(1))
    }

    @Test
    fun stepLimitProtectsFromInfiniteLoop() {
        val runtime = Runtime()
        runtime.assemble("main:\njmp main")
        val result = assertIs<ExecutionResult.Failed>(runtime.run(10))
        assertEquals(RuntimeError.STEP_LIMIT_EXCEEDED, result.error)
        assertEquals(10, result.steps)
        assertEquals(0, assertIs<ExecutionResult.Failed>(runtime.run(0)).steps)
    }

    @Test
    fun failureReportsSourceLine() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov ebx, 5\nmov eax, [ebx]\nret")
        val result = assertIs<ExecutionResult.Failed>(runtime.run())
        assertEquals(RuntimeError.INVALID_ADDRESS, result.error)
        assertEquals(3, result.line)
        assertEquals(4, result.address)
        assertTrue(runtime.logs.value.any { it.level == LogLevel.ERROR })
    }

    @Test
    fun debugStepExecutesOneInstruction() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, 1\nmov ebx, 2\nret")
        val first = assertIs<ExecutionResult.Executed>(runtime.step())
        assertEquals(0, first.address)
        assertEquals(Opcode.MOV, first.instruction.opcode)
        assertEquals(1, first.steps)
        assertEquals(1, runtime.registers.value.eax)
        assertEquals(0, runtime.registers.value.ebx)
        assertEquals(4, runtime.registers.value.eip)
    }

    @Test
    fun debugStepAfterCompletion() {
        val runtime = Runtime()
        runtime.assemble("main: ret")
        assertIs<ExecutionResult.Halted>(runtime.step())
        assertIs<ExecutionResult.Halted>(runtime.step())
        assertEquals(0, assertIs<ExecutionResult.Halted>(runtime.continueExecution()).steps)
    }

    @Test
    fun breakpointsPauseAndResume() {
        val runtime = Runtime()
        runtime.assemble(loopSource)
        assertFalse(runtime.addBreakpoint(1))
        assertTrue(runtime.addBreakpoint(8))
        assertEquals(setOf(8), runtime.breakpoints.value)
        val first = assertIs<ExecutionResult.Paused>(runtime.continueExecution())
        assertEquals(8, first.line)
        assertEquals(2, first.steps)
        assertEquals(4, assertIs<ExecutionResult.Paused>(runtime.continueExecution()).steps)
        assertEquals(4, assertIs<ExecutionResult.Paused>(runtime.continueExecution()).steps)
        val last = assertIs<ExecutionResult.Halted>(runtime.continueExecution())
        assertEquals(5, last.steps)
        assertEquals(3, runtime.registers.value.eax)
    }

    @Test
    fun breakpointManagement() {
        val runtime = Runtime()
        runtime.assemble(loopSource)
        assertTrue(runtime.addBreakpoint(8))
        assertTrue(runtime.removeBreakpoint(8))
        assertFalse(runtime.removeBreakpoint(8))
        runtime.addBreakpoint(8)
        runtime.clearBreakpoints()
        assertTrue(runtime.breakpoints.value.isEmpty())
        assertIs<ExecutionResult.Halted>(runtime.continueExecution())
    }

    @Test
    fun runIgnoresBreakpoints() {
        val runtime = Runtime()
        runtime.assemble(loopSource)
        runtime.addBreakpoint(8)
        assertIs<ExecutionResult.Halted>(runtime.run())
    }

    @Test
    fun userRegisterEditAffectsExecution() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, 5\nadd eax, 1\nret")
        runtime.step()
        assertTrue(runtime.setRegister("eax", 100))
        runtime.step()
        assertEquals(101, runtime.registers.value.eax)
        assertIs<ExecutionResult.Halted>(runtime.continueExecution())
    }

    @Test
    fun userSmallRegisterEdit() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, -1\nret")
        runtime.step()
        assertTrue(runtime.setRegister("al", 0))
        assertEquals(-256, runtime.registers.value.eax)
    }

    @Test
    fun invalidRegisterEditIsRejected() {
        val runtime = Runtime()
        runtime.assemble("main: ret")
        assertFalse(runtime.setRegister("eax", 4294967296L))
        assertFalse(runtime.setRegister("r9", 1))
        assertTrue(runtime.logs.value.any { it.level == LogLevel.ERROR })
    }

    @Test
    fun userInstructionPointerEdit() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, 1\nmov ebx, 2\nret")
        runtime.setInstructionPointer(4)
        runtime.step()
        assertEquals(0, runtime.registers.value.eax)
        assertEquals(2, runtime.registers.value.ebx)
    }

    @Test
    fun userMemoryEditAffectsExecution() {
        val runtime = Runtime()
        val success = assertIs<CompilationResult.Success>(
            runtime.assemble("section .data\nv dd 7\nsection .text\nmain:\nmov eax, [v]\nret")
        )
        assertEquals(8, success.symbols["v"])
        assertTrue(runtime.setMemoryWord(8, 42))
        assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals(42, runtime.registers.value.eax)
        assertFalse(runtime.setMemoryWord(5, 0))
        assertFalse(runtime.setMemoryWord(-4, 0))
        assertFalse(runtime.setMemoryWord(4096, 0))
    }

    @Test
    fun outputIsReturnedAndLogged() {
        val runtime = Runtime()
        runtime.assemble("main:\nPRINT_DEC 4, eax\nNEWLINE\nret")
        val result = assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals("0\n", result.output)
        assertTrue(runtime.logs.value.any { it.level == LogLevel.OUTPUT })
    }

    @Test
    fun stepReturnsOutput() {
        val runtime = Runtime()
        runtime.assemble("main:\nPRINT_DEC 4, 7\nret")
        assertEquals("7", assertIs<ExecutionResult.Executed>(runtime.step()).output)
    }

    @Test
    fun inputProviderIsUsed() {
        val runtime = Runtime(input = { "42" })
        runtime.assemble("main:\nGET_DEC 4, eax\nret")
        assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals(42, runtime.registers.value.eax)
    }

    @Test
    fun missingInputFailsRun() {
        val runtime = Runtime()
        runtime.assemble("main:\nGET_DEC 4, eax\nret")
        assertEquals(
            RuntimeError.INPUT_UNAVAILABLE,
            assertIs<ExecutionResult.Failed>(runtime.run()).error
        )
    }

    @Test
    fun resetClearsOutputAndRegisters() {
        val runtime = Runtime()
        runtime.assemble(maxProgram)
        runtime.run()
        assertTrue(runtime.reset())
        assertEquals("", runtime.output.value)
        assertEquals(0, runtime.registers.value.eax)
        assertEquals(0, runtime.registers.value.eip)
    }

    @Test
    fun logEntriesUseLocalTimeFormat() {
        val runtime = Runtime()
        runtime.assemble("main: ret")
        val entry = runtime.logs.value.first()
        assertTrue(entry.time.matches(Regex("\\d{2}:\\d{2}:\\d{2}")))
        assertTrue(entry.formatted.matches(Regex("\\[\\d{2}:\\d{2}:\\d{2}] .+")))
        assertEquals("Компиляция начата", entry.message)
    }

    @Test
    fun memorySnapshotMatchesImage() {
        val runtime = Runtime()
        val success =
            assertIs<CompilationResult.Success>(runtime.assemble("main:\nmov eax, 1\nret"))
        val snapshot = runtime.memorySnapshot()
        assertEquals(1024, snapshot.size)
        for (index in success.image.indices) assertEquals(success.image[index], snapshot[index])
        assertEquals(0, snapshot[500])
    }

    @Test
    fun sourceLineMapping() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, 1\nret")
        assertEquals(2, runtime.sourceLine(0))
        assertEquals(3, runtime.sourceLine(4))
        assertNull(runtime.sourceLine(1000))
    }

    @Test
    fun secondAssemblyReplacesProgram() {
        val runtime = Runtime()
        runtime.assemble("main:\nmov eax, 1\nret")
        runtime.run()
        runtime.assemble("main:\nmov eax, 2\nret")
        assertEquals("", runtime.output.value)
        assertIs<ExecutionResult.Halted>(runtime.run())
        assertEquals(2, runtime.registers.value.eax)
    }
}