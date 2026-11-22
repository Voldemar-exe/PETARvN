package org.example.project.components.runtime.model

import org.example.project.components.translator.model.Instruction

sealed interface ExecutionResult {
    val address: Int
    val steps: Int
    val output: String

    data class Executed(
        override val address: Int,
        val instruction: Instruction,
        override val steps: Int = 1,
        override val output: String = ""
    ) : ExecutionResult

    data class Halted(
        override val address: Int,
        override val steps: Int = 1,
        override val output: String = ""
    ) : ExecutionResult

    data class Paused(
        override val address: Int,
        val line: Int,
        override val steps: Int = 0,
        override val output: String = ""
    ) : ExecutionResult

    data class Failed(
        override val address: Int,
        val error: RuntimeError,
        val message: String,
        val line: Int? = null,
        override val steps: Int = 1,
        override val output: String = ""
    ) : ExecutionResult
}