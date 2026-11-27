package org.example.project.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.example.project.ui.contract.BackendLogKind
import org.example.project.ui.contract.RegisterValue
import org.example.project.ui.state.ExecutionStatus
import org.example.project.ui.state.ProcessorUiState
import org.example.project.ui.state.UiLog
import org.example.project.ui.theme.ProcessorTheme
import org.example.project.ui.util.TestTags
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProcessorUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun rendersWorkspaceAndBackendData() {
        val state = ProcessorUiState(
            status = ExecutionStatus.ERROR,
            registers = listOf(RegisterValue("EAX", 42, 32, changed = true)),
            input = "42",
            inputPrompt = "Введите число",
            output = "Результат: 42\n",
            logs = listOf(UiLog(1, "12:00:00", BackendLogKind.OUTPUT, "Вывод: 42")),
            errorMessage = "Ошибка выполнения",
        )
        rule.setContent { Workspace(state) }

        rule.onNodeWithTag(TestTags.EDITOR).assertIsDisplayed()
        rule.onNodeWithTag(TestTags.REGISTERS).assertIsDisplayed()
        rule.onNodeWithTag(TestTags.OUTPUT).assertIsDisplayed()
        rule.onNodeWithTag(TestTags.LOGS).assertIsDisplayed()
        rule.onNodeWithText("Вариант 10").assertIsDisplayed()
        rule.onNodeWithText("Двухадресная фон-Неймана").assertIsDisplayed()
        rule.onNodeWithText("Редактор").assertIsDisplayed()
        rule.onNode(hasText("0x0000002A")).assertIsDisplayed()
        rule.onAllNodes(hasText("42", substring = false))[0].assertIsDisplayed()
        rule.onNode(hasText("Результат: 42\n")).assertIsDisplayed()
        rule.onNodeWithTag(TestTags.INPUT_REQUEST).assertIsDisplayed()
        rule.onNodeWithTag(TestTags.ERROR).assertIsDisplayed()
        rule.onNodeWithText("O", substring = false).assertIsDisplayed()
        rule.onNode(hasText("ASSEMBLY")).assertDoesNotExist()
        rule.onNode(hasText("К новым сообщениям")).assertDoesNotExist()
        rule.onNode(hasText("Готов к запуску")).assertDoesNotExist()
    }

    @Test
    fun everyBackendRegisterIsVisibleWithoutScrolling() {
        val names = listOf(
            "EAX", "ECX", "EDX", "EBX", "ESP", "EBP", "ESI", "EDI",
            "AX", "CX", "DX", "BX", "SP", "BP", "SI", "DI",
            "AL", "CL", "DL", "BL", "AH", "CH", "DH", "BH", "EIP", "EFLAGS",
        )
        val registers = names.mapIndexed { index, name ->
            RegisterValue(name, index.toLong(), if (name.length == 2 && !name.startsWith("E")) 8 else 32)
        }
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.PAUSED, registers = registers)) }

        assertEquals(26, registers.size)
        names.forEach { name ->
            rule.onNodeWithTag(TestTags.REGISTER_PREFIX + name).assertIsDisplayed()
        }
    }

    @Test
    fun logTypesUseLetters() {
        val logs = BackendLogKind.entries.mapIndexed { index, kind ->
            UiLog(index.toLong() + 1, "12:00:0$index", kind, "Сообщение $index")
        }
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.PAUSED, logs = logs)) }

        listOf("I", "O", "W", "E").forEach { marker ->
            rule.onNodeWithText(marker, substring = false).assertIsDisplayed()
        }
    }

    @Test
    fun runningStateDisablesRunStepAndResetButEnablesStop() {
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.RUNNING)) }

        rule.onNodeWithTag(TestTags.RUN).assertIsNotEnabled()
        rule.onNodeWithTag(TestTags.STEP).assertIsNotEnabled()
        rule.onNodeWithTag(TestTags.STOP).assertIsEnabled()
        rule.onNodeWithTag(TestTags.RESET).assertIsNotEnabled()
    }

    @Test
    fun readyStateEnablesRunStepAndResetButDisablesStop() {
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.READY)) }

        rule.onNodeWithTag(TestTags.RUN).assertIsEnabled()
        rule.onNodeWithTag(TestTags.STEP).assertIsEnabled()
        rule.onNodeWithTag(TestTags.STOP).assertIsNotEnabled()
        rule.onNodeWithTag(TestTags.RESET).assertIsEnabled()
        rule.onAllNodes(hasText("Пока пусто"))[0].assertIsDisplayed()
    }

    @Test
    fun completedStateAllowsRunAndStepButNotStop() {
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.COMPLETED)) }

        rule.onNodeWithTag(TestTags.RUN).assertIsEnabled()
        rule.onNodeWithTag(TestTags.STEP).assertIsEnabled()
        rule.onNodeWithTag(TestTags.STOP).assertIsNotEnabled()
    }

    @Test
    fun resetButtonInvokesCallback() {
        var reset = false
        rule.setContent { Workspace(ProcessorUiState(status = ExecutionStatus.PAUSED), onReset = { reset = true }) }

        rule.onNodeWithTag(TestTags.RESET).performClick()

        assertTrue(reset)
    }

    @Test
    fun editorChangesActualSource() {
        var source = "main:\nret"
        rule.setContent {
            Workspace(
                ProcessorUiState(source = source),
                onSourceChange = { source = it },
            )
        }

        rule.onNodeWithTag(TestTags.EDITOR_INPUT).performTextReplacement("main:\nmov eax, 7\nret")
        assertEquals("main:\nmov eax, 7\nret", source)
    }

    @Test
    fun enabledInputControlSubmitsValue() {
        var submitted = false
        val state = ProcessorUiState(
            status = ExecutionStatus.WAITING_INPUT,
            input = "42",
            inputPrompt = "Введите число",
        )
        rule.setContent { Workspace(state, onSubmitInput = { submitted = true }) }

        rule.onNodeWithTag(TestTags.SUBMIT_INPUT).assertIsEnabled().performClick()
        assertTrue(submitted)
    }
}

@Composable
private fun Workspace(
    state: ProcessorUiState,
    onSourceChange: (String) -> Unit = {},
    onSubmitInput: () -> Unit = {},
    onReset: () -> Unit = {},
) {
    ProcessorTheme {
        ProcessorWorkspace(
            state = state,
            onSourceChange = onSourceChange,
            onRun = {},
            onStep = {},
            onStop = {},
            onReset = onReset,
            onInputChange = {},
            onSubmitInput = onSubmitInput,
        )
    }
}
