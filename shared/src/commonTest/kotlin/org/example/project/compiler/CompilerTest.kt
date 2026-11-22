package org.example.project.compiler

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.example.project.components.compiler.Compiler
import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.compiler.model.CompileError
import org.example.project.components.memory.Memory
import org.example.project.components.translator.InstructionCodec
import org.example.project.components.translator.model.Instruction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CompilerTest {

    private fun ok(source: String, memory: Memory = Memory()): CompilationResult.Success =
        assertIs(Compiler().compile(source, memory))

    private fun fail(
        source: String,
        error: CompileError,
        line: Int,
        memory: Memory = Memory()
    ): CompilationResult.Failure {
        val failure = assertIs<CompilationResult.Failure>(Compiler().compile(source, memory))
        assertEquals(error, failure.error, "строка ${failure.line}: ${failure.message}")
        assertEquals(line, failure.line)
        return failure
    }

    @Test
    fun referenceProgramCompiles() {
        val source = """%include "io.inc"
section .data
    test_data dd 6, 32, 25, -69, 'Z', -10, 100, -255, 255, 1024
    size dd 10

section .text
global main
main:
    mov ebp, esp; for correct debugging
    xor eax, eax ;here we store max element
    xor ebx, ebx
    xor ecx, ecx ;loop
    xor edx, edx

    mov ebx, test_data ;store address of dd
    mov ecx, [size] ;store size of test_data

    LOOP:
    mov edx, [ebx] ;store value of element of test_data
    add ebx, 4 ;increment iterator
    cmp edx, eax ;compare values
    jl LESS ;if lesser than 0, than go further
    mov eax, edx ;store new max
    LESS:
    dec ecx ;decrement reg with size
    jnz LOOP ;if not zero, than loop

    PRINT_DEC 4, eax ;print

    ret"""
        val memory = Memory()
        val success = ok(source, memory)
        assertEquals(0, success.entryPoint)
        assertEquals(64, success.dataStart)
        assertEquals(16, success.instructionCount)
        assertEquals(64, success.symbols["test_data"])
        assertEquals(104, success.symbols["size"])
        assertEquals(28, success.symbols["LOOP"])
        assertEquals(48, success.symbols["LESS"])
        val expected = listOf(
            0x04F60000, 0x3CE00000, 0x3CED8000, 0x3CE48000, 0x3CE90000,
            0x056C0040, 0x05E40068, 0x06698000, 0x0D6C0004, 0x1CE80000,
            0x57800030, 0x04E10000, 0x2CE40000, 0x5380001C, 0x6CE00000,
            0x64000000,
            6, 32, 25, -69, 90, -10, 100, -255, 255, 1024, 10
        )
        assertEquals(expected, success.image)
        for (index in expected.indices) assertEquals(expected[index], memory[index])
        assertEquals(0, memory[27])
        assertEquals(0, memory[1023])
        assertEquals(9, success.sourceMap[0])
        assertEquals(3, success.sourceMap[64])
    }

    @Test
    fun dotProductProgramCompiles() {
        val source = """
            section .data
            a dd 1, 2, 3, 4, 5, 6
            b dd 7, 8, 9, 10, 11, 12
            n dd 6
            section .text
            global main
            main:
                xor esi, esi
                xor edi, edi
                mov ebx, a
                mov ebp, b
                mov ecx, [n]
            LOOP:
                mov eax, [ebx]
                mov edx, [ebp]
                mul edx
                add esi, eax
                adc edi, edx
                add ebx, 4
                add ebp, 4
                dec ecx
                jnz LOOP
                PRINT_UDEC 4, edi
                PRINT_UDEC 4, esi
                ret
        """.trimIndent()
        val success = ok(source)
        assertEquals(17, success.instructionCount)
        assertEquals(68, success.dataStart)
        assertEquals(68, success.symbols["a"])
        assertEquals(92, success.symbols["b"])
        assertEquals(116, success.symbols["n"])
        assertEquals(20, success.symbols["LOOP"])
    }

    @Test
    fun labelWithoutColonInData() {
        val success = ok("section .data\nx dd 7\nsection .text\nmain:\nmov eax, [x]\nret")
        assertEquals(8, success.symbols["x"])
        assertEquals(7, success.image[2])
    }

    @Test
    fun labelWithoutColonBeforeInstruction() {
        val success = ok("main mov eax, 1\nret")
        assertEquals(0, success.entryPoint)
        assertEquals(2, success.instructionCount)
    }

    @Test
    fun loneLabelOnLine() {
        val success = ok("start\nmain: ret")
        assertEquals(0, success.symbols["start"])
        assertEquals(0, success.entryPoint)
    }

    @Test
    fun labelWithColonStillWorks() {
        val success = ok("section .data\nx: dd 7\nsection .text\nmain: ret")
        assertEquals(4, success.symbols["x"])
    }

    @Test
    fun unknownCommandIsNotTreatedAsLabel() {
        fail("foo eax", CompileError.PARSER_INSTRUCTION_EXPECTED, 1)
    }

    @Test
    fun minimalProgramAndDefaultSection() {
        val success = ok("main: ret")
        assertEquals(listOf(0x64000000), success.image)
        assertEquals(1, success.sourceMap[0])
    }

    @Test
    fun caseInsensitiveMnemonicsAndRegisters() {
        assertEquals(0x04E18000, ok("main:\nMOV EAX, EBX\nRET").image[0])
    }

    @Test
    fun forwardJumpResolvesToAbsoluteAddress() {
        val success = ok("main:\njmp fin\nmov eax, 1\nfin: ret")
        assertEquals(0x4B800008, success.image[0])
        assertEquals(8, success.symbols["fin"])
    }

    @Test
    fun multipleLabelsOnOneLine() {
        val success = ok("a: b: main: ret")
        assertEquals(0, success.symbols["a"])
        assertEquals(0, success.symbols["b"])
    }

    @Test
    fun entryPointNotFirstInstruction() {
        assertEquals(4, ok("hlt\nmain: ret").entryPoint)
    }

    @Test
    fun commentSemicolonInsideStringIsPreserved() {
        assertEquals(
            0x00623B61,
            ok("section .data\ns db \"a;b\", 0\nsection .text\nmain: ret").image[1]
        )
    }

    @Test
    fun hexAndBinaryLiterals() {
        val success =
            ok("section .data\nx dd 0xFF, 0b101, -0x10\nsection .text\nmain:\nmov eax, 0x10\nret")
        assertEquals(255, success.image[2])
        assertEquals(5, success.image[3])
        assertEquals(-16, success.image[4])
        assertEquals(16, success.image[0] and 0x7FFF)
    }

    @Test
    fun charLiterals() {
        val success =
            ok("section .data\nx dd 'Z', 'abcd'\ny db 'ab'\nsection .text\nmain:\nmov al, 'A'\nret")
        assertEquals(90, success.image[2])
        assertEquals(0x64636261, success.image[3])
        assertEquals(0x00006261, success.image[4])
        assertEquals(0x05200041, success.image[0])
    }

    @Test
    fun charConstantInDwIsZeroPadded() {
        val success = ok("section .data\nx dw 'A'\ny dw 'AB'\nsection .text\nmain: ret")
        assertEquals(65, success.image[1])
        assertEquals(0x4241, success.image[2])
        assertEquals(3, success.image.size)
        assertEquals(4, success.symbols["x"])
        assertEquals(8, success.symbols["y"])
        assertEquals(4, success.dataStart)
    }

    @Test
    fun dbAndDwPackingWithZeroPadding() {
        val db = ok("section .data\nx db 1,2,3,4,5\nsection .text\nmain: ret")
        assertEquals(0x04030201, db.image[1])
        assertEquals(5, db.image[2])
        val dw = ok("section .data\nx dw 1,2,3\nsection .text\nmain: ret")
        assertEquals(0x00020001, dw.image[1])
        assertEquals(3, dw.image[2])
        assertEquals(
            0x00004241,
            ok("section .data\ns db \"AB\",0\nsection .text\nmain: ret").image[1]
        )
    }

    @Test
    fun signedAndUnsignedData() {
        val success =
            ok("section .data\nx dd 4294967295, -2147483648\ny db -128, 255\nz dw -32768, 65535\nsection .text\nmain: ret")
        assertEquals(-1, success.image[1])
        assertEquals(Int.MIN_VALUE, success.image[2])
        assertEquals(0x0000FF80, success.image[3])
        assertEquals(-32768, success.image[4])
    }

    @Test
    fun labelAddressesInDataAndCode() {
        val success =
            ok("section .data\narr dd 7\nptr dd arr\nsection .text\nmain:\nmov ebx, arr\nret")
        assertEquals(8, success.symbols["arr"])
        assertEquals(12, success.symbols["ptr"])
        assertEquals(7, success.image[2])
        assertEquals(8, success.image[3])
        assertEquals(0x056C0008, success.image[0])
        assertEquals(0, ok("section .data\np dd main\nsection .text\nmain: ret").image[1])
    }

    @Test
    fun sectionSwitchingKeepsCodeAndDataContiguous() {
        val success = ok("section .text\nmain: ret\nsection .data\nd dd 5\nsection .text\nhlt")
        assertEquals(listOf(0x64000000, 0x68000000, 5), success.image)
        assertEquals(8, success.dataStart)
        assertEquals(8, success.symbols["d"])
    }

    @Test
    fun ioInstructionsCompile() {
        val source = "section .data\ns db \"hi\", 0\nv dd 7\nsection .text\nmain:\n" +
                "PRINT_DEC 4, eax\nPRINT_UDEC 2, [v]\nPRINT_DEC 1, -5\nPRINT_CHAR al\nPRINT_CHAR 'A'\n" +
                "PRINT_STRING s\nPRINT_STRING [ebx]\nNEWLINE\n" +
                "GET_DEC 4, eax\nGET_UDEC 2, [v]\nGET_CHAR bl\nGET_DEC 4, [ebx]\nret"
        val success = ok(source)
        assertEquals(13, success.instructionCount)
        assertEquals(52, success.dataStart)
        assertEquals(52, success.symbols["s"])
        assertEquals(56, success.symbols["v"])
    }

    @Test
    fun shiftsAndAliasesCompile() {
        assertEquals(
            5,
            ok("main:\nsll eax, 3\nslr ax, cl\nshl ebx, 0\nshr bl, 31\nret").instructionCount
        )
    }

    @Test
    fun jumpAliasesCompile() {
        assertEquals(3, ok("main:\nje fin\njne fin\nfin: ret").instructionCount)
    }

    @Test
    fun unaryAndExchangeFormsCompile() {
        val source = "main:\nmul edx\ndiv bx\nnot al\ninc si\ndec edi\n" +
                "xchg eax, ebx\nxchg eax, [ebx]\nxchg [ebx], eax\nxchg eax, [4]\nxchg [4], eax\nret"
        assertEquals(11, ok(source).instructionCount)
    }

    @Test
    fun memoryIsClearedBeforeLoading() {
        val memory = Memory()
        memory[500] = 123
        ok("main: ret", memory)
        assertEquals(0x64000000, memory[0])
        assertEquals(0, memory[500])
    }

    @Test
    fun sourceMapTracksLines() {
        val success = ok("main:\nmov eax, 1\nret")
        assertEquals(2, success.sourceMap[0])
        assertEquals(3, success.sourceMap[4])
    }

    @Test
    fun smallMemoryFits() {
        ok("main: ret", Memory(1))
    }

    @Test
    fun translatorFailureBecomesCompileFailure() {
        val failure = assertIs<CompilationResult.Failure>(
            Compiler(BrokenCodec()).compile(
                "main: ret",
                Memory()
            )
        )
        assertEquals(CompileError.INVALID_OPERAND_COMBINATION, failure.error)
        assertEquals(1, failure.line)
    }

    @Test
    fun emptySource() {
        fail("", CompileError.SYMBOL_UNDEFINED, 1)
    }

    @Test
    fun onlyData() {
        fail("section .data\nx dd 1", CompileError.SYMBOL_UNDEFINED, 2)
    }

    @Test
    fun mainInDataSection() {
        fail("section .data\nmain dd 1", CompileError.SYMBOL_UNDEFINED, 2)
    }

    @Test
    fun unavailableRegister() {
        fail("main:\nmov eip, eax", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun unavailableRegisterAsAddress() {
        fail("main:\nmov eax, [eip]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun unknownPercentDirective() {
        fail("%foo", CompileError.UNRECOGNISED_DIRECTIVE, 1)
    }

    @Test
    fun unknownSection() {
        fail("section .bss", CompileError.UNRECOGNISED_DIRECTIVE, 1)
    }

    @Test
    fun includeWithoutQuotes() {
        fail("%include io.inc", CompileError.UNRECOGNISED_DIRECTIVE, 1)
    }

    @Test
    fun globalWithoutName() {
        fail("global", CompileError.UNRECOGNISED_DIRECTIVE, 1)
    }

    @Test
    fun missingOperand() {
        fail("main:\nmov eax", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun extraOperand() {
        fail("main:\nadd eax, ebx, ecx", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun operandForZeroArity() {
        fail("main:\nret 1", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun registerSizeMismatch() {
        fail("main:\nadd eax, bx", CompileError.OPERAND_SIZE_MISMATCH, 2)
    }

    @Test
    fun memoryToMemory() {
        fail("main:\nmov [4], [ebx]", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun aluWithMemory() {
        fail("main:\nadd eax, [ebx]", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun shiftWithMemory() {
        fail("main:\nsll eax, [ebx]", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun unaryAluWithMemory() {
        fail("main:\ninc [ebx]", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun immediateAsDestination() {
        fail("main:\nmov 5, eax", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun getIntoImmediate() {
        fail("main:\nGET_DEC 4, 5", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun immediateIntoMemoryReportsSizeNotSpecified() {
        fail(
            "main:\nmov [a], 5\nsection .data\na dd 0",
            CompileError.OPERATION_SIZE_NOT_SPECIFIED,
            2
        )
        fail("main:\nmov [ebx], 5", CompileError.OPERATION_SIZE_NOT_SPECIFIED, 2)
    }

    @Test
    fun missingComma() {
        fail("main:\nmov eax ebx", CompileError.COMMA_EXPECTED, 2)
    }

    @Test
    fun trailingComma() {
        fail("main:\nmov eax,", CompileError.COMMA_EXPECTED, 2)
    }

    @Test
    fun leadingComma() {
        fail("main:\nmov ,eax", CompileError.COMMA_EXPECTED, 2)
    }

    @Test
    fun textAfterOperand() {
        fail("main:\nmov eax, ebx ecx", CompileError.COMMA_EXPECTED, 2)
    }

    @Test
    fun immediateOutOfRangeWithHint() {
        val failure = fail("main:\nmov eax, 16384", CompileError.VALUE_OUT_OF_RANGE, 2)
        assertTrue(failure.message.contains("dd"))
        fail("main:\nmov eax, -16385", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun addressBeyondField() {
        fail("main:\nmov eax, [32768]", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun addressBeyondMemory() {
        fail("main:\nmov eax, [5000]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun unalignedDataAddress() {
        fail("main:\nmov eax, [5]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun unalignedJumpAddress() {
        fail("main:\njmp 6", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun baseWithOffsetUnsupported() {
        fail("main:\nmov eax, [ebx+4]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun scaledAddressUnsupported() {
        fail("main:\nmov eax, [ebx*2]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun nonDwordAddressRegister() {
        fail("main:\nmov eax, [ax]", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun emptyBrackets() {
        fail("main:\nmov eax, []", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun unclosedBracket() {
        fail("main:\nmov eax, [ebx", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }

    @Test
    fun shiftCountWrongRegister() {
        fail("main:\nsll eax, bl", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun shiftCountTooBig() {
        fail("main:\nsll eax, 32", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun unknownJumpLabel() {
        fail("main:\njmp nowhere", CompileError.SYMBOL_UNDEFINED, 2)
    }

    @Test
    fun unknownDataLabel() {
        fail("main:\nmov eax, missing", CompileError.SYMBOL_UNDEFINED, 2)
    }

    @Test
    fun unknownLabelInData() {
        fail(
            "section .data\np dd nowhere\nsection .text\nmain: ret",
            CompileError.SYMBOL_UNDEFINED,
            2
        )
    }

    @Test
    fun duplicateLabelSameLine() {
        fail("a: a: ret", CompileError.SYMBOL_REDEFINED, 1)
    }

    @Test
    fun duplicateLabelAcrossLines() {
        fail("main:\nmain: ret", CompileError.SYMBOL_REDEFINED, 2)
    }

    @Test
    fun duplicateLabelWithoutColon() {
        fail("section .data\nx dd 1\nx dd 2", CompileError.SYMBOL_REDEFINED, 3)
    }

    @Test
    fun labelNamedAsRegister() {
        fail("eax: ret", CompileError.LABEL_OR_INSTRUCTION_EXPECTED, 1)
    }

    @Test
    fun labelNamedAsMnemonic() {
        fail("mov: ret", CompileError.LABEL_OR_INSTRUCTION_EXPECTED, 1)
    }

    @Test
    fun malformedNumber() {
        fail("section .data\nx dd 12x", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun numberOverflow() {
        fail("main:\nmov eax, 99999999999999999999", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun dbValueTooBig() {
        fail("section .data\nx db 256", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun dbValueTooSmall() {
        fail("section .data\nx db -129", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun dwValueTooBig() {
        fail("section .data\nx dw 65536", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun ddValueTooBig() {
        fail("section .data\nx dd 4294967296", CompileError.VALUE_OUT_OF_RANGE, 2)
    }

    @Test
    fun tooLongCharLiteral() {
        fail("section .data\nx dd 'abcde'", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun multiCharInInstruction() {
        fail("main:\nmov eax, 'ab'", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun stringInDd() {
        fail("section .data\nx dd \"ab\"", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun nonByteStringChar() {
        fail("section .data\ns db \"я\"", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun unterminatedString() {
        fail("section .data\nx db \"abc", CompileError.INVALID_CONSTANT, 2)
    }

    @Test
    fun dataWithoutValues() {
        fail("section .data\nx dd", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun printWrongSize() {
        fail("main:\nPRINT_DEC 3, eax", CompileError.OPERATION_SIZE_NOT_SPECIFIED, 2)
    }

    @Test
    fun printSizeNotNumber() {
        fail("main:\nPRINT_DEC eax, ebx", CompileError.OPERATION_SIZE_NOT_SPECIFIED, 2)
    }

    @Test
    fun printMissingOperand() {
        fail("main:\nPRINT_DEC 4", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun printRegisterSizeMismatch() {
        fail("main:\nPRINT_DEC 4, ax", CompileError.OPERAND_SIZE_MISMATCH, 2)
    }

    @Test
    fun printCharRegisterSizeMismatch() {
        fail("main:\nPRINT_CHAR eax", CompileError.OPERAND_SIZE_MISMATCH, 2)
    }

    @Test
    fun printStringLiteral() {
        fail("main:\nPRINT_STRING \"hi\"", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun printStringRegister() {
        fail("main:\nPRINT_STRING eax", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun xchgWithImmediate() {
        fail("main:\nxchg eax, 5", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun jumpToRegister() {
        fail("main:\njmp eax", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun jumpThroughMemory() {
        fail("main:\njmp [ebx]", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun codeInDataSection() {
        fail("section .data\nmov eax, ebx", CompileError.INVALID_SECTION, 2)
    }

    @Test
    fun dataInTextSection() {
        fail("section .text\nx dd 1", CompileError.INVALID_SECTION, 2)
    }

    @Test
    fun programTooLarge() {
        fail("main:\nret\nhlt", CompileError.VALUE_OUT_OF_RANGE, 3, Memory(1))
    }

    @Test
    fun malformedSourcesNeverThrow() {
        val sources = listOf(
            "main:\nmov", "main:\nmov ,eax", "main:\nmov eax,", "main:\nmov [",
            "main:\nmov eax, [", "main:\ndd", "section", "%", "global", "main:\njmp",
            "main:\n'", "main:\nmov eax, '", "main:\nmov eax, \"ab", ":::",
            "main:\nmov eax, [ebx", "main:\nret extra", "main:\nmov eax, 1 2",
            "main:\nmov eax, [[ebx]]", "main:\nmov dword [4], 5"
        )
        for (source in sources) assertIs<CompilationResult.Failure>(
            Compiler().compile(source),
            source
        )
    }

    @Test
    fun printImmediateConstantIsAllowed() {
        val success = ok("main:\nPRINT_DEC 4, -5\nPRINT_UDEC 1, 255\nPRINT_CHAR 'A'\nret")
        assertEquals(4, success.instructionCount)
    }

    @Test
    fun printStringAcceptsBareLabelAsAddress() {
        val success = ok("section .data\ns db \"hi\", 0\nsection .text\nmain:\nPRINT_STRING s\nret")
        assertEquals(2, success.instructionCount)
        assertEquals(8, success.symbols["s"])
        assertEquals(0x7B800008, success.image[0])
    }

    @Test
    fun inputStillRejectsImmediateDestination() {
        fail("main:\nGET_DEC 4, 5", CompileError.INVALID_OPERAND_COMBINATION, 2)
        fail("main:\nGET_CHAR 7", CompileError.INVALID_OPERAND_COMBINATION, 2)
    }

    @Test
    fun printStringNumericAddressIsValidated() {
        ok("main:\nPRINT_STRING 8\nret")
        fail("main:\nPRINT_STRING 6\nret", CompileError.INVALID_EFFECTIVE_ADDRESS, 2)
    }
}

private class BrokenCodec : InstructionCodec {
    override fun encode(instruction: Instruction): Int =
        throw IllegalArgumentException("поломанный переводчик")

    override fun decode(word: Int): Instruction =
        throw IllegalArgumentException("поломанный переводчик")
}