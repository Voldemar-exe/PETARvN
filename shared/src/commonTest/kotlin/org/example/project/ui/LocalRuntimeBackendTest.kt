package org.example.project.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.example.project.backend.LocalRuntimeBackend
import org.example.project.ui.contract.BackendEvent
import org.example.project.ui.state.DEFAULT_SOURCE
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalRuntimeBackendTest {
    @Test
    fun realRuntimeRunPublishesOutputRegistersCompletionAndTotalSteps() = withBackend { backend, events ->
        backend.run(1, SIMPLE_PROGRAM)
        await(events) { it is BackendEvent.Completed }

        val state = events.filterIsInstance<BackendEvent.State>().last()
        assertEquals(42L, state.registers.single { it.name == "EAX" }.value)
        assertEquals(26, state.registers.size)
        assertEquals("42", events.filterIsInstance<BackendEvent.Output>().last().text)
        assertTrue(events.any { it is BackendEvent.Completed })
        val completion = events.filterIsInstance<BackendEvent.Log>()
            .last { it.entry.message.startsWith("Программа завершена, шагов") }
        assertEquals("Программа завершена, шагов 4", completion.entry.message)
    }

    @Test
    fun defaultProgramFromSuppliedTestsPrintsMaximum() = withBackend { backend, events ->
        backend.run(1, DEFAULT_SOURCE)
        await(events) { it is BackendEvent.Completed }

        assertEquals("1024", events.filterIsInstance<BackendEvent.Output>().last().text)
        assertEquals(1024L, events.filterIsInstance<BackendEvent.State>().last().registers.single { it.name == "EAX" }.value)
        val completion = events.filterIsInstance<BackendEvent.Log>()
            .last { it.entry.message.startsWith("Программа завершена, шагов") }
        val steps = completion.entry.message.substringAfterLast(' ').toInt()
        assertTrue(steps > 50)
    }

    @Test
    fun dotProductProgramFromSuppliedTestsPrints217() = withBackend { backend, events ->
        backend.run(1, DOT_PRODUCT_PROGRAM)
        await(events) { it is BackendEvent.Completed }

        assertEquals("217", events.filterIsInstance<BackendEvent.Output>().last().text)
        val registers = events.filterIsInstance<BackendEvent.State>().last().registers.associateBy { it.name }
        assertEquals(217L, registers.getValue("ESI").value)
        assertEquals(0L, registers.getValue("EDI").value)
        assertEquals(72L, registers.getValue("EAX").value)
        assertEquals(0L, registers.getValue("EDX").value)
    }

    @Test
    fun repeatedRunStartsFromTheBeginning() = withBackend { backend, events ->
        backend.run(1, SIMPLE_PROGRAM)
        backend.run(2, SIMPLE_PROGRAM)
        await(events) { events.count { event -> event is BackendEvent.Completed } == 2 }

        assertEquals(listOf(1L, 2L), events.filterIsInstance<BackendEvent.Completed>().map { it.sessionId })
        assertEquals("42", events.filterIsInstance<BackendEvent.Output>().last().text)
        assertEquals(42L, events.filterIsInstance<BackendEvent.State>().last().registers.single { it.name == "EAX" }.value)
    }

    @Test
    fun resetClearsOutputAndAllowsSteppingTheLoadedProgram() = withBackend { backend, events ->
        backend.run(1, SIMPLE_PROGRAM)
        backend.reset(2, SIMPLE_PROGRAM)
        await(events) { it is BackendEvent.Reset && it.sessionId == 2L }

        assertTrue(events.any { it is BackendEvent.Reset && it.sessionId == 2L })
        assertEquals("", events.filterIsInstance<BackendEvent.Output>().last().text)
        val resetState = events.filterIsInstance<BackendEvent.State>().last()
        assertEquals(0L, resetState.registers.single { it.name == "EAX" }.value)
        assertEquals(0L, resetState.registers.single { it.name == "EIP" }.value)
        assertEquals(4096L, resetState.registers.single { it.name == "ESP" }.value)
        assertEquals(4096L, resetState.registers.single { it.name == "SP" }.value)
        assertEquals(2L, resetState.registers.single { it.name == "EFLAGS" }.value)
        assertEquals(null, resetState.currentLine)

        backend.step(2, SIMPLE_PROGRAM)
        await(events) { it is BackendEvent.Paused && it.sessionId == 2L }
        assertTrue(events.any { it is BackendEvent.Paused && it.sessionId == 2L })
        assertEquals(40L, events.filterIsInstance<BackendEvent.State>().last().registers.single { it.name == "EAX" }.value)
    }

    @Test
    fun realRuntimeInputIsForwarded() = withBackend { backend, events ->
        val execution = launch(Dispatchers.Default) {
            backend.run(1, "main:\nGET_DEC 4, eax\nret")
        }

        await(events) { it is BackendEvent.InputRequested }
        backend.submitInput(1, "42")
        withTimeout(5_000) { execution.join() }

        assertEquals(42L, events.filterIsInstance<BackendEvent.State>().last().registers.single { it.name == "EAX" }.value)
        assertTrue(events.any { it is BackendEvent.Completed })
    }

    @Test
    fun realRuntimeStopsCooperatively() = withBackend { backend, events ->
        val execution = launch(Dispatchers.Default) {
            backend.run(1, "main:\njmp main")
        }

        await(events) { it is BackendEvent.State }
        backend.stop(1)
        await(events) { it is BackendEvent.Stopped }
        withTimeout(5_000) { execution.join() }
    }

    @Test
    fun stopWhileWaitingForInputDoesNotReportFailure() = withBackend { backend, events ->
        val execution = launch(Dispatchers.Default) {
            backend.run(1, "main:\nGET_DEC 4, eax\nret")
        }

        await(events) { it is BackendEvent.InputRequested }
        backend.stop(1)
        withTimeout(5_000) { execution.join() }
        await(events) { it is BackendEvent.Stopped }

        assertTrue(events.any { it is BackendEvent.Stopped })
        assertFalse(events.any { it is BackendEvent.Failed })
    }

    @Test
    fun realRuntimeCompilationFailureHasLine() = withBackend { backend, events ->
        backend.run(1, "foo eax")
        val failure = events.filterIsInstance<BackendEvent.Failed>().single()

        assertEquals(1, failure.line)
        assertTrue(failure.message.isNotEmpty())
    }

    private fun withBackend(
        block: suspend CoroutineScope.(LocalRuntimeBackend, List<BackendEvent>) -> Unit,
    ) = runBlocking {
        val backend = LocalRuntimeBackend()
        val events = CopyOnWriteArrayList<BackendEvent>()
        val collector = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            backend.events.collect(events::add)
        }
        try {
            withTimeout(20_000) {
                block(backend, events)
            }
        } finally {
            backend.close()
            collector.cancelAndJoin()
        }
    }

    private suspend fun await(events: List<BackendEvent>, predicate: (BackendEvent) -> Boolean) {
        withTimeout(5_000) {
            while (events.none(predicate)) delay(10)
        }
    }

    private companion object {
        const val SIMPLE_PROGRAM = "main:\nmov eax, 40\nadd eax, 2\nPRINT_DEC 4, eax\nret"
        val DOT_PRODUCT_PROGRAM = """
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
    }
}
