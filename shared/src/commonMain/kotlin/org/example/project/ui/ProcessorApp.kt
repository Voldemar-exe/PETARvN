package org.example.project.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.example.project.ui.components.AssemblyEditor
import org.example.project.ui.components.EventLogPanel
import org.example.project.ui.components.InputPanel
import org.example.project.ui.components.MemoryPanel
import org.example.project.ui.components.OutputPanel
import org.example.project.ui.components.PanelHeading
import org.example.project.ui.components.RegistersPanel
import org.example.project.ui.state.ExecutionStatus
import org.example.project.ui.state.ProcessorUiState
import org.example.project.ui.theme.BlueSlate
import org.example.project.ui.theme.CoralGlow
import org.example.project.ui.theme.CoralTint
import org.example.project.ui.theme.JetBlack
import org.example.project.ui.theme.PaperWhite
import org.example.project.ui.theme.ProcessorTheme
import org.example.project.ui.theme.Silver
import org.example.project.ui.theme.SoftSurface
import org.example.project.ui.util.TestTags

@Composable
fun ProcessorApp(controller: ProcessorController) {
    val state by controller.state.collectAsState()
    ProcessorTheme {
        ProcessorWorkspace(
            state = state,
            onSourceChange = controller::updateSource,
            onRun = controller::run,
            onStep = controller::step,
            onStop = controller::stop,
            onReset = controller::reset,
            onInputChange = controller::updateInput,
            onSubmitInput = controller::submitInput,
        )
    }
}

@Composable
fun ProcessorWorkspace(
    state: ProcessorUiState,
    onSourceChange: (String) -> Unit,
    onRun: () -> Unit,
    onStep: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
    onInputChange: (String) -> Unit,
    onSubmitInput: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = PaperWhite) {
        Column(Modifier.fillMaxSize().background(PaperWhite)) {
            ControlBar(
                status = state.status,
                onRun = onRun,
                onStep = onStep,
                onStop = onStop,
                onReset = onReset,
            )
            HorizontalDivider(color = Silver)

            if (state.errorMessage != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(CoralTint)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag(TestTags.ERROR),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(CoralGlow, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = state.errorMessage,
                        color = JetBlack,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                HorizontalDivider(color = Silver)
            }

            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(0.65f).fillMaxHeight()) {
                    PanelHeading("Редактор")
                    AssemblyEditor(
                        source = state.source,
                        onSourceChange = onSourceChange,
                        readOnly = state.status.editorReadOnly,
                        currentLine = state.currentLine,
                        modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    )
                }
                VerticalDivider(color = Silver)
                Column(Modifier.weight(0.65f).fillMaxHeight()) {
                    RegistersPanel(
                        registers = state.registers,
                        modifier = Modifier.weight(0.35f).fillMaxHeight(),
                    )
                    HorizontalDivider(color = Silver)
                    MemoryPanel(
                        output = state.memoryWords,
                        modifier = Modifier.weight(0.08f).fillMaxHeight(),
                    )
                }
            }

            HorizontalDivider(color = Silver)
            Row(Modifier.fillMaxWidth().height(228.dp)) {
                InputPanel(
                    state = state,
                    onInputChange = onInputChange,
                    onSubmit = onSubmitInput,
                    modifier = Modifier.weight(0.27f).fillMaxHeight(),
                )
                VerticalDivider(color = Silver)
                OutputPanel(
                    output = state.output,
                    modifier = Modifier.weight(0.28f).fillMaxHeight(),
                )
                VerticalDivider(color = Silver)
                EventLogPanel(
                    logs = state.logs,
                    modifier = Modifier.weight(0.45f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun ControlBar(
    status: ExecutionStatus,
    onRun: () -> Unit,
    onStep: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Вариант 10", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Двухадресная фон-Неймана",
                    color = BlueSlate,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (status.label.isNotEmpty()) {
                    Spacer(Modifier.width(16.dp))
                    Box(
                        Modifier.size(7.dp).background(
                            if (status == ExecutionStatus.RUNNING ||
                                status == ExecutionStatus.STEPPING ||
                                status == ExecutionStatus.WAITING_INPUT ||
                                status == ExecutionStatus.ERROR
                            ) CoralGlow else BlueSlate,
                            RoundedCornerShape(2.dp),
                        ),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        status.label,
                        modifier = Modifier.testTag(TestTags.STATUS),
                        color = JetBlack,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Button(
            onClick = onRun,
            modifier = Modifier.testTag(TestTags.RUN),
            enabled = status.canRun,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CoralGlow,
                contentColor = JetBlack,
                disabledContainerColor = SoftSurface,
                disabledContentColor = Silver,
            ),
            contentPadding = ButtonDefaults.ContentPadding,
        ) {
            Text("Запустить")
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onStep,
            modifier = Modifier.testTag(TestTags.STEP),
            enabled = status.canStep,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (status.canStep) BlueSlate else Silver),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = BlueSlate,
                disabledContentColor = Silver,
            ),
        ) {
            Text("Шаг")
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onStop,
            modifier = Modifier.testTag(TestTags.STOP),
            enabled = status.canStop,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (status.canStop) BlueSlate else Silver),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = BlueSlate,
                disabledContentColor = Silver,
            ),
        ) {
            Text("Стоп")
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.testTag(TestTags.RESET),
            enabled = status.canReset,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (status.canReset) BlueSlate else Silver),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = BlueSlate,
                disabledContentColor = Silver,
            ),
        ) {
            Text("Сброс")
        }
    }
}
