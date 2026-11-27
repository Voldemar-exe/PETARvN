package org.example.project.components.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.example.project.components.compiler.Compiler
import org.example.project.components.compiler.model.CompilationResult
import org.example.project.components.memory.Memory
import org.example.project.components.memory.MemoryMap
import org.example.project.components.processor.Processor
import org.example.project.components.processor.ProcessorState
import org.example.project.components.runtime.model.ExecutionResult
import org.example.project.components.runtime.model.LogEntry
import org.example.project.components.runtime.model.LogLevel
import org.example.project.components.runtime.model.RuntimeError
import org.example.project.components.translator.InstructionCodec
import org.example.project.components.translator.Translator
import java.time.LocalTime

class Runtime(
    private val memory: Memory = Memory(),
    private val compiler: Compiler = Compiler(),
    codec: InstructionCodec = Translator(),
    private val input: () -> String? = { null }
) {

    private val processor = Processor(memory, codec, { appendOutput(it) }, input)
    private val logBuffer = mutableListOf<LogEntry>()
    private val logFlow = MutableStateFlow<List<LogEntry>>(emptyList())
    private val outputText = MutableStateFlow("")
    private val programFlow = MutableStateFlow<CompilationResult?>(null)
    private val breakpointLines = MutableStateFlow<Set<Int>>(emptySet())
    private val text = StringBuilder()

    val registers: StateFlow<ProcessorState> = processor.state
    val memoryState: StateFlow<Memory> = MutableStateFlow(memory).asStateFlow()
    val logs: StateFlow<List<LogEntry>> = logFlow.asStateFlow()
    val output: StateFlow<String> = outputText.asStateFlow()
    val program: StateFlow<CompilationResult?> = programFlow.asStateFlow()
    val breakpoints: StateFlow<Set<Int>> = breakpointLines.asStateFlow()

    fun assemble(source: String): CompilationResult {
        log(LogLevel.INFO, "Компиляция начата")
        val result = compiler.compile(source, memory)
        programFlow.value = result
        when (result) {
            is CompilationResult.Failure -> log(
                LogLevel.ERROR,
                "Строка ${result.line}: ${result.message}"
            )

            is CompilationResult.Success -> {
                log(
                    LogLevel.INFO,
                    "Компиляция завершена успешно: команд ${result.instructionCount}, данные с адреса ${result.dataStart}"
                )
                restart(result.entryPoint)
                log(LogLevel.INFO, "Программа загружена в память, вход: ${result.entryPoint}")
            }
        }
        return result
    }

    fun run(stepLimit: Int = DEFAULT_STEP_LIMIT): ExecutionResult {
        val success = readyProgram() ?: return notLoaded()
        restart(success.entryPoint)
        log(LogLevel.INFO, "Выполнение начато")
        return execute(stepLimit, stopAtBreakpoints = false)
    }

    fun step(): ExecutionResult {
        if (programFlow.value !is CompilationResult.Success) return notLoaded()
        val result = withTotals(processor.step(), 1)
        logResult(result)
        return result
    }

    fun continueExecution(stepLimit: Int = DEFAULT_STEP_LIMIT): ExecutionResult {
        readyProgram() ?: return notLoaded()
        if (processor.isHalted) {
            log(LogLevel.INFO, "Программа уже завершена")
            return ExecutionResult.Halted(processor.state.value.eip, 0, outputText.value)
        }
        log(LogLevel.INFO, "Продолжение выполнения")
        return execute(stepLimit, stopAtBreakpoints = true)
    }

    fun reset(): Boolean {
        val success = readyProgram() ?: return false
        restart(success.entryPoint)
        log(LogLevel.INFO, "Состояние сброшено")
        return true
    }

    fun addBreakpoint(line: Int): Boolean {
        val success = programFlow.value as? CompilationResult.Success
        if (success == null || line !in success.sourceMap.values) {
            log(LogLevel.ERROR, "В строке $line нет команды, точка останова не добавлена")
            return false
        }
        breakpointLines.value += line
        log(LogLevel.INFO, "Точка останова добавлена: строка $line")
        return true
    }

    fun removeBreakpoint(line: Int): Boolean {
        if (line !in breakpointLines.value) return false
        breakpointLines.value -= line
        log(LogLevel.INFO, "Точка останова снята: строка $line")
        return true
    }

    fun clearBreakpoints() {
        breakpointLines.value = emptySet()
        log(LogLevel.INFO, "Все точки останова сняты")
    }

    fun setRegister(name: String, value: Long): Boolean {
        val changed = processor.writeRegister(name, value)
        if (changed) log(LogLevel.INFO, "Регистр $name = $value")
        else log(LogLevel.ERROR, "Не удалось записать $value в регистр $name")
        return changed
    }

    fun setInstructionPointer(address: Int) {
        processor.setInstructionPointer(address)
        log(LogLevel.INFO, "Счётчик команд = $address")
    }

    fun setMemoryWord(address: Int, value: Int): Boolean {
        if (!MemoryMap.isValid(address, memory)) {
            log(LogLevel.ERROR, "Недопустимый адрес памяти $address")
            return false
        }
        memory[MemoryMap.wordIndex(address)] = value
        log(LogLevel.INFO, "Память [$address] = $value")
        return true
    }

    fun sourceLine(address: Int): Int? =
        (programFlow.value as? CompilationResult.Success)?.sourceMap?.get(address)

    fun memorySnapshot(): List<Int> = List(memory.sizeWords) { memory[it] }

    private fun execute(stepLimit: Int, stopAtBreakpoints: Boolean): ExecutionResult {
        var steps = 0
        while (true) {
            val address = processor.state.value.eip
            if (steps >= stepLimit) {
                log(LogLevel.ERROR, "Превышен предел шагов: $stepLimit")
                return ExecutionResult.Failed(
                    address,
                    RuntimeError.STEP_LIMIT_EXCEEDED,
                    "Превышен предел шагов: $stepLimit",
                    sourceLine(address),
                    steps,
                    outputText.value
                )
            }
            val line = sourceLine(address)
            if (stopAtBreakpoints && steps > 0 && line != null && line in breakpointLines.value) {
                log(LogLevel.INFO, "Останов на точке останова, строка $line")
                return ExecutionResult.Paused(address, line, steps, outputText.value)
            }
            steps++
            val result = processor.step()
            if (result is ExecutionResult.Executed) continue
            val total = withTotals(result, steps)
            logResult(total)
            return total
        }
    }

    private fun withTotals(result: ExecutionResult, steps: Int): ExecutionResult {
        val output = outputText.value
        return when (result) {
            is ExecutionResult.Executed -> result.copy(steps = steps, output = output)
            is ExecutionResult.Halted -> result.copy(steps = steps, output = output)
            is ExecutionResult.Paused -> result.copy(steps = steps, output = output)
            is ExecutionResult.Failed -> result.copy(
                steps = steps,
                output = output,
                line = sourceLine(result.address)
            )
        }
    }

    private fun logResult(result: ExecutionResult) {
        when (result) {
            is ExecutionResult.Executed ->
                log(
                    LogLevel.INFO,
                    "Шаг: адрес ${result.address}, команда ${result.instruction.opcode.name}"
                )

            is ExecutionResult.Halted -> log(
                LogLevel.INFO,
                "Программа завершена, шагов ${result.steps}"
            )

            is ExecutionResult.Paused -> log(
                LogLevel.INFO,
                "Останов на точке останова, строка ${result.line}"
            )

            is ExecutionResult.Failed ->
                log(
                    LogLevel.ERROR,
                    "Ошибка ${result.error}: ${result.message} (адрес ${result.address}, строка ${result.line})"
                )
        }
    }

    private fun readyProgram(): CompilationResult.Success? {
        val success = programFlow.value as? CompilationResult.Success
        if (success == null) log(
            LogLevel.ERROR,
            "Программа не загружена: сначала выполните компиляцию"
        )
        return success
    }

    private fun notLoaded(): ExecutionResult {
        log(LogLevel.ERROR, "Программа не загружена: сначала выполните компиляцию")
        return ExecutionResult.Failed(
            -1, RuntimeError.PROGRAM_NOT_LOADED,
            "Программа не загружена", steps = 0, output = outputText.value
        )
    }

    private fun restart(entryPoint: Int) {
        text.clear()
        outputText.value = ""
        processor.reset(entryPoint)
    }

    private fun appendOutput(value: String) {
        text.append(value)
        outputText.value = text.toString()
        log(LogLevel.OUTPUT, "Вывод: ${value.replace("\n", "\\n")}")
    }

    private fun log(level: LogLevel, message: String) {
        logBuffer.add(LogEntry(timestamp(), level, message))
        if (logBuffer.size > LOG_LIMIT) logBuffer.removeAt(0)
        logFlow.value = logBuffer.toList()
    }

    private fun timestamp(): String {
        val now = LocalTime.now()
        return "${pad(now.hour)}:${pad(now.minute)}:${pad(now.second)}"
    }

    private fun pad(value: Int): String = if (value < 10) "0$value" else value.toString()

    companion object {
        const val DEFAULT_STEP_LIMIT = 100_000
        const val LOG_LIMIT = 500
    }
}