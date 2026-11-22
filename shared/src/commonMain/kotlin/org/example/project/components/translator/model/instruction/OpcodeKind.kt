package org.example.project.components.translator.model.instruction

enum class OpcodeKind {
    DATA,
    ALU,
    SHIFT,
    JUMP,
    PRINT_NUMBER,
    PRINT_CHAR,
    PRINT_STRING,
    GET_NUMBER,
    GET_CHAR,
    CONTROL;

    val hasSizeArgument: Boolean get() = this == PRINT_NUMBER || this == GET_NUMBER
    val isByteOnly: Boolean get() = this == PRINT_CHAR || this == GET_CHAR
    val isSizeless: Boolean get() = this == JUMP || this == CONTROL || this == PRINT_STRING
    val takesAddress: Boolean get() = this == JUMP || this == PRINT_STRING
    val forbidsMemory: Boolean get() = this == ALU || this == SHIFT
    val writesResult: Boolean
        get() = this == DATA || this == ALU || this == SHIFT || this == GET_NUMBER || this == GET_CHAR
}