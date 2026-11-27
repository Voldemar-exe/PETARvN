package org.example.project.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.Dispatchers
import org.example.project.backend.LocalRuntimeBackend
import org.example.project.ui.state.ExecutionStatus
import org.example.project.ui.util.TestTags
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProcessorRuntimeUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun inputEnteredInUiReachesRealRuntimeAndProducesOutput() {
        val controller = ProcessorController(LocalRuntimeBackend(), Dispatchers.Default)
        try {
            rule.setContent { ProcessorApp(controller) }
            rule.onNodeWithTag(TestTags.EDITOR_INPUT).performTextReplacement(INPUT_PROGRAM)
            rule.onNodeWithTag(TestTags.RUN).performClick()
            rule.waitUntil(5_000) { controller.state.value.status == ExecutionStatus.WAITING_INPUT }

            rule.onNodeWithTag(TestTags.INPUT).assertIsEnabled().performTextReplacement("42")
            rule.onNodeWithTag(TestTags.SUBMIT_INPUT).assertIsEnabled().performClick()
            rule.waitUntil(5_000) { controller.state.value.status == ExecutionStatus.COMPLETED }

            assertEquals("42", controller.state.value.output)
            assertEquals(null, controller.state.value.currentLine)
            assertTrue(controller.state.value.registers.none { it.changed })
            rule.onNode(
                hasText("42") and hasAnyAncestor(hasTestTag(TestTags.OUTPUT)),
            ).assertIsDisplayed()
        } finally {
            controller.close()
        }
    }

    @Test
    fun stopButtonInterruptsRealContinuousRun() {
        val controller = ProcessorController(LocalRuntimeBackend(), Dispatchers.Default)
        try {
            rule.setContent { ProcessorApp(controller) }
            rule.onNodeWithTag(TestTags.EDITOR_INPUT).performTextReplacement("main:\njmp main")
            rule.onNodeWithTag(TestTags.RUN).performClick()
            rule.waitUntil(5_000) { controller.state.value.registers.isNotEmpty() }

            rule.onNodeWithTag(TestTags.STOP).assertIsEnabled().performClick()
            rule.waitUntil(5_000) { controller.state.value.status == ExecutionStatus.STOPPED }

            rule.onNodeWithTag(TestTags.RUN).assertIsEnabled()
            rule.onNodeWithTag(TestTags.STEP).assertIsEnabled()
        } finally {
            controller.close()
        }
    }

    private companion object {
        const val INPUT_PROGRAM = "main:\nGET_DEC 4, eax\nPRINT_DEC 4, eax\nret"
    }
}
