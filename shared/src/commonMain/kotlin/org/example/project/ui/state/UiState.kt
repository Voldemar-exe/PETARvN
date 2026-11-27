package org.example.project.ui.state

import org.example.project.ui.contract.BackendLogKind
import org.example.project.ui.contract.RegisterValue

enum class ExecutionStatus(val label: String) {
    READY(""),
    RUNNING("Выполняется"),
    STEPPING("Выполняется шаг"),
    WAITING_INPUT("Ожидается ввод"),
    STOPPING("Останавливается"),
    PAUSED("Пауза после шага"),
    STOPPED("Остановлено"),
    COMPLETED("Завершено"),
    ERROR("Ошибка");

    val canRun: Boolean
        get() = this == READY || this == PAUSED || this == STOPPED || this == COMPLETED || this == ERROR

    val canStep: Boolean
        get() = this == READY || this == PAUSED || this == STOPPED || this == COMPLETED

    val canReset: Boolean get() = !editorReadOnly

    val canStop: Boolean
        get() = this == RUNNING || this == WAITING_INPUT

    val editorReadOnly: Boolean
        get() = this == RUNNING || this == STEPPING || this == WAITING_INPUT || this == STOPPING
}

data class UiLog(
    val id: Long,
    val time: String,
    val kind: BackendLogKind,
    val message: String,
)

data class ProcessorUiState(
    val source: String = DEFAULT_SOURCE,
    val status: ExecutionStatus = ExecutionStatus.READY,
    val registers: List<RegisterValue> = emptyList(),
    val memoryWords: String = "",
    val input: String = "",
    val inputPrompt: String? = null,
    val inputResumeStatus: ExecutionStatus = ExecutionStatus.RUNNING,
    val output: String = "",
    val logs: List<UiLog> = emptyList(),
    val currentLine: Int? = null,
    val errorMessage: String? = null,
    val sessionId: Long = 0,
    val programLoaded: Boolean = false,
)

// The maximum-search program from the supplied RuntimeTest.
val DEFAULT_SOURCE = """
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
