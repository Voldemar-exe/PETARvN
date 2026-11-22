package org.example.project.components.compiler.model

class CompileException(
    val line: Int,
    val error: CompileError,
    message: String
) : Exception(message)