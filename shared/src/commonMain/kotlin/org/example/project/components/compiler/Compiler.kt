package org.example.project.components.compiler

import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.compiler.model.CompileException
import org.example.project.components.compiler.utils.ProgramAssembler
import org.example.project.components.compiler.utils.SourceParser
import org.example.project.components.memory.Memory
import org.example.project.components.translator.InstructionCodec
import org.example.project.components.translator.Translator


class Compiler(
    codec: InstructionCodec = Translator(),
    private val parser: SourceParser = SourceParser()
) {

    private val assembler = ProgramAssembler(codec)

    fun compile(source: String): CompilationResult = compile(source, Memory())

    fun compile(source: String, memory: Memory): CompilationResult {
        val lines = source.lines()
        return try {
            val program = parser.parse(lines)
            val result = assembler.assemble(program, memory, lines.size)
            memory.clear()
            for (index in result.image.indices) memory[index] = result.image[index]
            result
        } catch (e: CompileException) {
            CompilationResult.Failure(e.line, e.error, e.message ?: e.error.defaultMessage)
        }
    }
}