package org.example.project.components.compiler.model

sealed class CompilationResult {
    data class Success(
        val image: List<Int>,
        val entryPoint: Int,
        val symbols: Map<String, Int>,
        val sourceMap: Map<Int, Int>,
        val instructionCount: Int,
        val dataStart: Int
    ) : CompilationResult()

    data class Failure(
        val line: Int,
        val error: CompileError,
        val message: String
    ) : CompilationResult()
}