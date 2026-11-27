package org.example.project.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.runtime.Runtime as ProcessorRuntime
import org.example.project.components.runtime.model.ExecutionResult
import org.example.project.components.runtime.model.LogLevel
import org.example.project.components.translator.model.instruction.Register
import org.example.project.ui.contract.BackendEvent
import org.example.project.ui.contract.BackendLog
import org.example.project.ui.contract.BackendLogKind
import org.example.project.ui.contract.ProcessorBackend
import org.example.project.ui.contract.RegisterValue
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.LinkedBlockingQueue

/** Translates the supplied Runtime API into UI events; executes no instructions itself. */
class LocalRuntimeBackend : ProcessorBackend {
    private val mutableEvents = MutableSharedFlow<BackendEvent>(extraBufferCapacity = 4096)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    @Volatile
    private var stopRequested = false

    @Volatile
    private var closed = false

    private var activeSessionId = 0L
    private var loadedSource: String? = null
    private var runtime: ProcessorRuntime? = null
    private var inputQueue: LinkedBlockingQueue<InputMessage>? = null
    private var logCursor = 0

    override val events: Flow<BackendEvent> = mutableEvents

    override suspend fun run(sessionId: Long, source: String) = withContext(Dispatchers.IO) {
        if (closed) return@withContext
        val current = prepare(sessionId, source) ?: return@withContext
        var steps = 0

        while (!closed && activeSessionId == sessionId) {
            if (stopRequested) {
                mutableEvents.emit(BackendEvent.Stopped(sessionId))
                return@withContext
            }
            if (steps >= ProcessorRuntime.DEFAULT_STEP_LIMIT) {
                val message = "Превышен предел шагов: ${ProcessorRuntime.DEFAULT_STEP_LIMIT}"
                mutableEvents.emit(BackendEvent.Log(sessionId, backendLog(BackendLogKind.ERROR, message)))
                mutableEvents.emit(BackendEvent.Failed(sessionId, message, current.sourceLine(current.registers.value.eip)))
                return@withContext
            }

            val result = current.step()
            steps++
            if (stopRequested && result is ExecutionResult.Failed) {
                mutableEvents.emit(BackendEvent.Stopped(sessionId))
                return@withContext
            }
            publishSnapshot(
                sessionId = sessionId,
                current = current,
                completedSteps = if (result is ExecutionResult.Halted) steps else null,
                executedAddress = result.address,
            )

            if (stopRequested) {
                mutableEvents.emit(BackendEvent.Stopped(sessionId))
                return@withContext
            }

            when (result) {
                is ExecutionResult.Executed -> delay(RUN_STEP_DELAY_MS)
                is ExecutionResult.Halted -> {
                    mutableEvents.emit(BackendEvent.Completed(sessionId))
                    return@withContext
                }
                is ExecutionResult.Paused -> {
                    mutableEvents.emit(BackendEvent.Paused(sessionId))
                    return@withContext
                }
                is ExecutionResult.Failed -> {
                    mutableEvents.emit(BackendEvent.Failed(sessionId, result.message, result.line))
                    return@withContext
                }
            }
        }
    }

    override suspend fun step(sessionId: Long, source: String) = withContext(Dispatchers.IO) {
        if (closed) return@withContext
        val current = if (
            runtime == null || activeSessionId != sessionId || loadedSource != source
        ) {
            prepare(sessionId, source) ?: return@withContext
        } else {
            stopRequested = false
            activeSessionId = sessionId
            runtime!!
        }

        val result = current.step()
        publishSnapshot(
            sessionId = sessionId,
            current = current,
            executedAddress = result.address,
        )

        when {
            stopRequested -> mutableEvents.emit(BackendEvent.Stopped(sessionId))
            result is ExecutionResult.Executed -> mutableEvents.emit(BackendEvent.Paused(sessionId))
            result is ExecutionResult.Halted -> mutableEvents.emit(BackendEvent.Completed(sessionId))
            result is ExecutionResult.Paused -> mutableEvents.emit(BackendEvent.Paused(sessionId))
            result is ExecutionResult.Failed -> mutableEvents.emit(
                BackendEvent.Failed(sessionId, result.message, result.line)
            )
        }
    }

    override suspend fun reset(sessionId: Long, source: String) = withContext(Dispatchers.IO) {
        if (closed) return@withContext
        prepare(sessionId, source, showCurrentLine = false) ?: return@withContext
        mutableEvents.emit(BackendEvent.Reset(sessionId))
    }

    override suspend fun stop(sessionId: Long) {
        if (activeSessionId != sessionId) return
        stopRequested = true
        inputQueue?.offer(InputMessage(null))
        mutableEvents.emit(
            BackendEvent.Log(sessionId, backendLog(BackendLogKind.INFO, "Запрошена остановка"))
        )
    }

    override suspend fun submitInput(sessionId: Long, value: String) {
        if (activeSessionId != sessionId || closed) return
        inputQueue?.offer(InputMessage(value))
        mutableEvents.emit(
            BackendEvent.Log(sessionId, backendLog(BackendLogKind.INFO, "Ввод передан: $value"))
        )
    }

    override fun close() {
        closed = true
        stopRequested = true
        inputQueue?.offer(InputMessage(null))
    }

    private suspend fun prepare(
        sessionId: Long,
        source: String,
        showCurrentLine: Boolean = true,
    ): ProcessorRuntime? {
        stopRequested = false
        activeSessionId = sessionId
        loadedSource = source
        logCursor = 0

        val queue = LinkedBlockingQueue<InputMessage>()
        inputQueue = queue
        val current = ProcessorRuntime(input = { awaitInput(sessionId, queue) })
        runtime = current

        when (val compilation = current.assemble(source)) {
            is CompilationResult.Failure -> {
                publishSnapshot(sessionId, current)
                mutableEvents.emit(
                    BackendEvent.Failed(sessionId, "Строка ${compilation.line}: ${compilation.message}", compilation.line)
                )
                return null
            }
            is CompilationResult.Success -> publishSnapshot(sessionId, current, showCurrentLine = showCurrentLine)
        }
        return current
    }

    private fun awaitInput(sessionId: Long, queue: LinkedBlockingQueue<InputMessage>): String? {
        runBlocking {
            mutableEvents.emit(
                BackendEvent.InputRequested(sessionId, "Программа запросила данные. Введите значение и нажмите «Передать».")
            )
            mutableEvents.emit(
                BackendEvent.Log(sessionId, backendLog(BackendLogKind.INFO, "Запрошен пользовательский ввод"))
            )
        }
        return queue.take().value
    }

    private suspend fun publishSnapshot(
        sessionId: Long,
        current: ProcessorRuntime,
        completedSteps: Int? = null,
        showCurrentLine: Boolean = true,
        executedAddress: Int? = null,
    ) {
        val logs = current.logs.value
        if (logs.size < logCursor) logCursor = 0
        val newLogs = logs.drop(logCursor)
        newLogs.forEachIndexed { index, entry ->
            val kind = when (entry.level) {
                LogLevel.INFO -> BackendLogKind.INFO
                LogLevel.OUTPUT -> BackendLogKind.OUTPUT
                LogLevel.ERROR -> BackendLogKind.ERROR
            }
            val isCompletion = completedSteps != null && index == newLogs.lastIndex &&
                entry.level == LogLevel.INFO && entry.message.startsWith("Программа завершена, шагов")
            val message = if (isCompletion) "Программа завершена, шагов $completedSteps" else entry.message
            mutableEvents.emit(BackendEvent.Log(sessionId, BackendLog(entry.time, kind, message)))
        }
        logCursor = logs.size

        mutableEvents.emit(BackendEvent.Output(sessionId, current.output.value))
        val processorState = current.registers.value
        val registers = Register.entries.map { register ->
            val raw = processorState.read(register)
            RegisterValue(
                name = register.name,
                value = signedValue(raw, register.width.bits),
                bits = register.width.bits,
            )
        } + listOf(
            RegisterValue("EIP", processorState.eip.toLong(), 32),
            RegisterValue("EFLAGS", processorState.eflags.toLong(), 32),
        )
        mutableEvents.emit(
            BackendEvent.State(
                sessionId = sessionId,
                registers = registers,
                currentLine = if (showCurrentLine) {
                    current.sourceLine(executedAddress ?: processorState.eip)
                } else {
                    null
                },
            )
        )
    }

    private fun signedValue(raw: Int, bits: Int): Long = when (bits) {
        8 -> raw.toByte().toLong()
        16 -> raw.toShort().toLong()
        else -> raw.toLong()
    }

    private fun backendLog(kind: BackendLogKind, message: String): BackendLog =
        BackendLog(LocalTime.now().format(timeFormatter), kind, message)

    private data class InputMessage(val value: String?)

    private companion object {
        // Makes intermediate states visible and keeps Stop reachable during Run.
        const val RUN_STEP_DELAY_MS = 50L
    }
}
