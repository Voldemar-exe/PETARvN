package org.example.project.components.compiler.model.program

import org.example.project.components.memory.Memory

class ParsedProgram {
    val code = mutableListOf<CodeItem>()
    val data = mutableListOf<DataItem>()
    val codeSymbols = mutableMapOf<String, Int>()
    val dataSymbols = mutableMapOf<String, Int>()
    val codeLines = mutableMapOf<Int, Int>()
    val dataLines = mutableMapOf<Int, Int>()

    val codeBytes: Int get() = code.size * Memory.WORD_BYTES
    val dataBytes: Int get() = data.sumOf { it.wordLength * Memory.WORD_BYTES }

    fun hasSymbol(name: String): Boolean = name in codeSymbols || name in dataSymbols
}