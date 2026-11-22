package org.example.project.components.compiler.model

enum class CompileError(val defaultMessage: String) {
    PARSER_INSTRUCTION_EXPECTED("parser: instruction expected"),
    LABEL_OR_INSTRUCTION_EXPECTED("label or instruction expected at start of line"),
    COMMA_EXPECTED("comma or end of line expected"),
    SYMBOL_UNDEFINED("symbol not defined"),
    SYMBOL_REDEFINED("symbol redefined"),
    INVALID_OPERAND_COMBINATION("invalid combination of opcode and operands"),
    OPERAND_SIZE_MISMATCH("mismatch in operand sizes"),
    OPERATION_SIZE_NOT_SPECIFIED("operation size not specified"),
    INVALID_EFFECTIVE_ADDRESS("invalid effective address"),
    VALUE_OUT_OF_RANGE("value out of range"),
    INVALID_CONSTANT("invalid constant"),
    UNRECOGNISED_DIRECTIVE("unrecognised directive"),
    INVALID_SECTION("invalid section for this statement")
}