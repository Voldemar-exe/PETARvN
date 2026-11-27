package org.example.project.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.example.project.ui.contract.BackendEvent
import org.example.project.ui.contract.ProcessorBackend

sealed interface FakeCommand {
    val sessionId: Long

    data class Run(override val sessionId: Long, val source: String) : FakeCommand
    data class Step(override val sessionId: Long, val source: String) : FakeCommand
    data class Reset(override val sessionId: Long, val source: String) : FakeCommand
    data class Stop(override val sessionId: Long) : FakeCommand
    data class Input(override val sessionId: Long, val value: String) : FakeCommand
}

class FakeBackend : ProcessorBackend {
    private val mutableEvents = MutableSharedFlow<BackendEvent>(extraBufferCapacity = 128)
    val commands = mutableListOf<FakeCommand>()

    override val events: Flow<BackendEvent> = mutableEvents

    override suspend fun run(sessionId: Long, source: String) {
        commands += FakeCommand.Run(sessionId, source)
    }

    override suspend fun step(sessionId: Long, source: String) {
        commands += FakeCommand.Step(sessionId, source)
    }

    override suspend fun reset(sessionId: Long, source: String) {
        commands += FakeCommand.Reset(sessionId, source)
    }

    override suspend fun stop(sessionId: Long) {
        commands += FakeCommand.Stop(sessionId)
    }

    override suspend fun submitInput(sessionId: Long, value: String) {
        commands += FakeCommand.Input(sessionId, value)
    }

    fun emit(event: BackendEvent) {
        check(mutableEvents.tryEmit(event)) { "Test event buffer is full" }
    }
}
