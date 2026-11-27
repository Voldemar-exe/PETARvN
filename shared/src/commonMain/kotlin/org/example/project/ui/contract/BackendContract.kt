package org.example.project.ui.contract

import kotlinx.coroutines.flow.Flow
import org.example.project.components.memory.Memory

/** UI-independent boundary for a local library, process, or another adapter. */
interface ProcessorBackend {
    val events: Flow<BackendEvent>

    suspend fun run(sessionId: Long, source: String)
    suspend fun step(sessionId: Long, source: String)
    suspend fun reset(sessionId: Long, source: String)
    suspend fun stop(sessionId: Long)
    suspend fun submitInput(sessionId: Long, value: String)
    fun close() = Unit
}

data class RegisterValue(
    val name: String,
    val value: Long,
    val bits: Int,
    val changed: Boolean = false,
) {
    val hex: String
        get() {
            val mask = if (bits >= 64) ULong.MAX_VALUE else (1UL shl bits) - 1UL
            val digits = (bits + 3) / 4
            return "0x" + (value.toULong() and mask).toString(16)
                .uppercase()
                .padStart(digits, '0')
        }

    val decimal: String get() = value.toString()
}

enum class BackendLogKind { INFO, OUTPUT, WARNING, ERROR }

data class BackendLog(
    val time: String,
    val kind: BackendLogKind,
    val message: String,
)

sealed interface BackendEvent {
    val sessionId: Long

    data class State(
        override val sessionId: Long,
        val registers: List<RegisterValue>,
        val memoryState: Memory,
        val currentLine: Int?,
    ) : BackendEvent

    data class Output(override val sessionId: Long, val text: String) : BackendEvent
    data class Log(override val sessionId: Long, val entry: BackendLog) : BackendEvent

    data class InputRequested(
        override val sessionId: Long,
        val prompt: String,
    ) : BackendEvent

    data class Paused(override val sessionId: Long) : BackendEvent
    data class Reset(override val sessionId: Long) : BackendEvent
    data class Completed(override val sessionId: Long) : BackendEvent
    data class Stopped(override val sessionId: Long) : BackendEvent

    data class Failed(
        override val sessionId: Long,
        val message: String,
        val line: Int? = null,
    ) : BackendEvent
}
