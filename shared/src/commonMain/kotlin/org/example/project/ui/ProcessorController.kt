package org.example.project.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.example.project.ui.contract.BackendEvent
import org.example.project.ui.contract.ProcessorBackend
import org.example.project.ui.state.ExecutionStatus
import org.example.project.ui.state.ProcessorUiState
import org.example.project.ui.state.UiLog
import kotlin.collections.plus

class ProcessorController(
    private val backend: ProcessorBackend,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(ProcessorUiState())
    private var nextSessionId = 0L
    private var nextLogId = 0L

    val state = mutableState.asStateFlow()

    init {
        scope.launch { backend.events.collect(::handleEvent) }
    }

    fun updateSource(source: String) {
        if (mutableState.value.status.editorReadOnly) return
        mutableState.update {
            it.copy(
                source = source,
                status = ExecutionStatus.READY,
                programLoaded = false,
                currentLine = null,
                inputPrompt = null,
                errorMessage = null,
            )
        }
    }

    fun updateInput(input: String) {
        if (mutableState.value.status == ExecutionStatus.WAITING_INPUT) {
            mutableState.update { it.copy(input = input) }
        }
    }

    fun run() {
        val snapshot = mutableState.value
        if (!snapshot.status.canRun) return
        val sessionId = ++nextSessionId
        mutableState.update {
            it.copy(
                status = ExecutionStatus.RUNNING,
                registers = emptyList(),
                memoryWords = "",
                output = "",
                input = "",
                inputPrompt = null,
                errorMessage = null,
                currentLine = null,
                sessionId = sessionId,
                programLoaded = false,
            )
        }
        scope.launch { executeSafely(sessionId) { backend.run(sessionId, snapshot.source) } }
    }

    fun step() {
        val snapshot = mutableState.value
        if (!snapshot.status.canStep) return
        val restart = !snapshot.programLoaded || snapshot.status == ExecutionStatus.COMPLETED
        val sessionId = if (restart) ++nextSessionId else snapshot.sessionId
        mutableState.update {
            it.copy(
                status = ExecutionStatus.STEPPING,
                registers = if (restart) emptyList() else it.registers,
                memoryWords = it.memoryWords,
                output = if (restart) "" else it.output,
                input = "",
                inputPrompt = null,
                errorMessage = null,
                sessionId = sessionId,
                programLoaded = if (restart) false else it.programLoaded,
            )
        }
        scope.launch { executeSafely(sessionId) { backend.step(sessionId, snapshot.source) } }
    }

    fun reset() {
        val snapshot = mutableState.value
        if (!snapshot.status.canReset) return
        val sessionId = ++nextSessionId
        mutableState.update {
            it.copy(
                status = ExecutionStatus.READY,
                registers = emptyList(),
                memoryWords = "",
                output = "",
                input = "",
                inputPrompt = null,
                errorMessage = null,
                currentLine = null,
                sessionId = sessionId,
                programLoaded = false,
            )
        }
        scope.launch { executeSafely(sessionId) { backend.reset(sessionId, snapshot.source) } }
    }

    fun stop() {
        val snapshot = mutableState.value
        if (!snapshot.status.canStop) return
        mutableState.update { it.copy(status = ExecutionStatus.STOPPING) }
        scope.launch { executeSafely(snapshot.sessionId) { backend.stop(snapshot.sessionId) } }
    }

    fun submitInput() {
        val snapshot = mutableState.value
        if (snapshot.status != ExecutionStatus.WAITING_INPUT || snapshot.input.isEmpty()) return
        val value = snapshot.input
        mutableState.update {
            it.copy(status = it.inputResumeStatus, input = "", inputPrompt = null)
        }
        scope.launch {
            executeSafely(snapshot.sessionId) { backend.submitInput(snapshot.sessionId, value) }
        }
    }

    fun close() {
        backend.close()
        scope.cancel()
    }

    private suspend fun executeSafely(sessionId: Long, action: suspend () -> Unit) {
        try {
            action()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            handleEvent(
                BackendEvent.Failed(
                    sessionId = sessionId,
                    message = error.message ?: "Неизвестная ошибка адаптера",
                )
            )
        }
    }

    private fun handleEvent(event: BackendEvent) {
        mutableState.update { current ->
            if (event.sessionId != current.sessionId) return@update current

            when (event) {
                is BackendEvent.State -> {
                    val previous = current.registers.associateBy { it.name }
                    current.copy(
                        registers = event.registers.map { register ->
                            register.copy(
                                changed = previous.isNotEmpty() && previous[register.name]?.value != register.value
                            )
                        },
                        memoryWords = event.memoryState.pubWords.toString(),
                        currentLine = event.currentLine,
                    )
                }
                is BackendEvent.Output -> current.copy(output = event.text)
                is BackendEvent.Log -> {
                    val entry = event.entry
                    current.copy(
                        logs = current.logs + UiLog(++nextLogId, entry.time, entry.kind, entry.message)
                    )
                }
                is BackendEvent.InputRequested -> current.copy(
                    inputResumeStatus = if (current.status == ExecutionStatus.STEPPING) {
                        ExecutionStatus.STEPPING
                    } else {
                        ExecutionStatus.RUNNING
                    },
                    status = ExecutionStatus.WAITING_INPUT,
                    inputPrompt = event.prompt,
                )
                is BackendEvent.Paused -> current.copy(
                    status = ExecutionStatus.PAUSED,
                    programLoaded = true,
                    inputPrompt = null,
                )
                is BackendEvent.Reset -> current.copy(
                    status = ExecutionStatus.READY,
                    programLoaded = true,
                    inputPrompt = null,
                )
                is BackendEvent.Completed -> current.copy(
                    status = ExecutionStatus.COMPLETED,
                    registers = current.registers.map { it.copy(changed = false) },
                    memoryWords = current.memoryWords,
                    currentLine = null,
                    programLoaded = true,
                    inputPrompt = null,
                )
                is BackendEvent.Stopped -> current.copy(
                    status = ExecutionStatus.STOPPED,
                    programLoaded = true,
                    inputPrompt = null,
                )
                is BackendEvent.Failed -> current.copy(
                    status = ExecutionStatus.ERROR,
                    errorMessage = event.message,
                    currentLine = event.line ?: current.currentLine,
                    inputPrompt = null,
                )
            }
        }
    }
}
