package org.example.project.components.runtime.model

enum class RuntimeError(val defaultMessage: String) {
    PROGRAM_NOT_LOADED("programm not loaded"),
    STEP_LIMIT_EXCEEDED("step limit exceeded"),
    INVALID_OPCODE("invalid opcode"),
    INVALID_ADDRESS("invalid address"),
    DIVISION_BY_ZERO("division by zero"),
    DIVISION_OVERFLOW("division overflow"),
    INPUT_UNAVAILABLE("input unavailable"),
    INPUT_INVALID("invalid input")
}