package org.example.project.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.example.project.ui.contract.BackendEvent
import org.example.project.ui.contract.BackendLog
import org.example.project.ui.contract.BackendLogKind
import org.example.project.ui.contract.RegisterValue
import org.example.project.ui.state.ExecutionStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProcessorControllerTest {
    private fun fixture(
        testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler,
    ): Triple<FakeBackend, ProcessorController, String> {
        val backend = FakeBackend()
        val controller = ProcessorController(
            backend = backend,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        return Triple(backend, controller, "main:\nmov eax, 1\nret")
    }

    @Test
    fun runTransmitsSourceAndBlocksDuplicateRun() = runTest {
        val (backend, controller, source) = fixture(testScheduler)
        controller.updateSource(source)
        controller.run()
        controller.run()

        assertEquals(1, backend.commands.size)
        assertEquals(FakeCommand.Run(1, source), backend.commands.single())
        assertEquals(ExecutionStatus.RUNNING, controller.state.value.status)
        assertTrue(controller.state.value.status.canStop)
        assertFalse(controller.state.value.status.canStep)
        controller.close()
    }

    @Test
    fun runAfterCompletionStartsANewSessionAndClearsExecutionState() = runTest {
        val (backend, controller, source) = fixture(testScheduler)
        controller.updateSource(source)
        controller.run()
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EAX", 42, 32)), 2))
        backend.emit(BackendEvent.Output(1, "42"))
        backend.emit(BackendEvent.Completed(1))

        controller.run()

        assertEquals<List<FakeCommand>>(
            listOf(FakeCommand.Run(1, source), FakeCommand.Run(2, source)),
            backend.commands,
        )
        assertEquals(2L, controller.state.value.sessionId)
        assertEquals(ExecutionStatus.RUNNING, controller.state.value.status)
        assertTrue(controller.state.value.registers.isEmpty())
        assertEquals("", controller.state.value.output)
        assertEquals(null, controller.state.value.currentLine)
        controller.close()
    }

    @Test
    fun stepTransmitsSourceOnceAndContinuesSameSession() = runTest {
        val (backend, controller, source) = fixture(testScheduler)
        controller.updateSource(source)
        controller.step()
        backend.emit(BackendEvent.Paused(1))
        controller.step()

        assertEquals<List<FakeCommand>>(
            listOf(FakeCommand.Step(1, source), FakeCommand.Step(1, source)),
            backend.commands,
        )
        assertEquals(1L, controller.state.value.sessionId)
        assertEquals(ExecutionStatus.STEPPING, controller.state.value.status)
        assertFalse(controller.state.value.status.canStop)
        controller.close()
    }

    @Test
    fun stepAfterCompletionRestartsFromANewSession() = runTest {
        val (backend, controller, source) = fixture(testScheduler)
        controller.updateSource(source)
        controller.step()
        backend.emit(BackendEvent.Output(1, "old"))
        backend.emit(BackendEvent.Completed(1))
        controller.step()

        assertEquals<List<FakeCommand>>(
            listOf(FakeCommand.Step(1, source), FakeCommand.Step(2, source)),
            backend.commands,
        )
        assertEquals(2L, controller.state.value.sessionId)
        assertEquals(ExecutionStatus.STEPPING, controller.state.value.status)
        assertEquals("", controller.state.value.output)
        controller.close()
    }

    @Test
    fun resetCreatesANewSessionAndClearsExecutionState() = runTest {
        val (backend, controller, source) = fixture(testScheduler)
        controller.updateSource(source)
        controller.step()
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EAX", 42, 32)), 2))
        backend.emit(BackendEvent.Output(1, "42"))
        backend.emit(BackendEvent.Paused(1))

        controller.reset()

        assertEquals(FakeCommand.Reset(2, source), backend.commands.last())
        assertEquals(2L, controller.state.value.sessionId)
        assertEquals(ExecutionStatus.READY, controller.state.value.status)
        assertTrue(controller.state.value.registers.isEmpty())
        assertEquals("", controller.state.value.output)
        assertEquals(null, controller.state.value.currentLine)
        backend.emit(BackendEvent.Reset(2))
        assertTrue(controller.state.value.programLoaded)
        controller.close()
    }

    @Test
    fun stateUpdatesRegistersHexIntAndChangedFlags() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EAX", 0, 32)), 2))
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EAX", 42, 32)), 3))

        val register = controller.state.value.registers.single()
        assertEquals("0x0000002A", register.hex)
        assertEquals("42", register.decimal)
        assertTrue(register.changed)
        assertEquals(3, controller.state.value.currentLine)
        controller.close()
    }

    @Test
    fun inputRequestAndSubmissionReturnToExecution() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.InputRequested(1, "Введите число"))
        controller.updateInput("42")
        controller.submitInput()

        assertEquals(FakeCommand.Input(1, "42"), backend.commands.last())
        assertEquals(ExecutionStatus.RUNNING, controller.state.value.status)
        assertEquals(null, controller.state.value.inputPrompt)
        assertEquals("", controller.state.value.input)
        controller.close()
    }

    @Test
    fun inputDuringStepReturnsToStepping() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.step()
        backend.emit(BackendEvent.InputRequested(1, "Введите число"))
        controller.updateInput("7")
        controller.submitInput()

        assertEquals(FakeCommand.Input(1, "7"), backend.commands.last())
        assertEquals(ExecutionStatus.STEPPING, controller.state.value.status)
        controller.close()
    }

    @Test
    fun outputLogsAndCompletionAreReactive() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.Output(1, "42\n"))
        backend.emit(BackendEvent.Log(1, BackendLog("12:00:01", BackendLogKind.OUTPUT, "Вывод: 42")))
        backend.emit(BackendEvent.Completed(1))

        assertEquals("42\n", controller.state.value.output)
        assertEquals("Вывод: 42", controller.state.value.logs.single().message)
        assertEquals(ExecutionStatus.COMPLETED, controller.state.value.status)
        assertTrue(controller.state.value.status.canRun)
        assertTrue(controller.state.value.status.canStep)
        controller.close()
    }

    @Test
    fun completionClearsSourceAndRegisterHighlighting() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EIP", 0, 32)), 8))
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EIP", 64, 32)), 2))
        assertTrue(controller.state.value.registers.single().changed)
        assertEquals(2, controller.state.value.currentLine)

        backend.emit(BackendEvent.Completed(1))

        assertEquals(ExecutionStatus.COMPLETED, controller.state.value.status)
        assertEquals(null, controller.state.value.currentLine)
        assertFalse(controller.state.value.registers.single().changed)
        controller.close()
    }

    @Test
    fun stopTransitionsThroughStoppingToStopped() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        controller.stop()

        assertEquals(FakeCommand.Stop(1), backend.commands.last())
        assertEquals(ExecutionStatus.STOPPING, controller.state.value.status)
        assertFalse(controller.state.value.status.canRun)

        backend.emit(BackendEvent.Stopped(1))
        assertEquals(ExecutionStatus.STOPPED, controller.state.value.status)
        assertTrue(controller.state.value.status.canStep)
        controller.close()
    }

    @Test
    fun staleEventsFromPreviousRunAreIgnored() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.Output(1, "old"))
        backend.emit(BackendEvent.Completed(1))
        controller.run()
        backend.emit(BackendEvent.Output(1, "stale"))
        backend.emit(BackendEvent.State(1, listOf(RegisterValue("EAX", 999, 32)), 99))
        backend.emit(BackendEvent.Failed(1, "stale error"))
        backend.emit(BackendEvent.Output(2, "current"))

        assertEquals("current", controller.state.value.output)
        assertTrue(controller.state.value.registers.isEmpty())
        assertEquals(null, controller.state.value.errorMessage)
        assertEquals(ExecutionStatus.RUNNING, controller.state.value.status)
        assertEquals(2L, controller.state.value.sessionId)
        controller.close()
    }

    @Test
    fun failuresExposeMessageAndSourceLine() = runTest {
        val (backend, controller, _) = fixture(testScheduler)
        controller.run()
        backend.emit(BackendEvent.Failed(1, "Деление на ноль", 7))

        assertEquals(ExecutionStatus.ERROR, controller.state.value.status)
        assertEquals("Деление на ноль", controller.state.value.errorMessage)
        assertEquals(7, controller.state.value.currentLine)
        assertIs<FakeCommand.Run>(backend.commands.single())
        controller.close()
    }
}
