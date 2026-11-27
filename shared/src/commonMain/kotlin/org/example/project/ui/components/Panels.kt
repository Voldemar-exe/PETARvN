package org.example.project.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.project.ui.theme.AppTextSelection
import org.example.project.ui.theme.BlueSlate
import org.example.project.ui.theme.CoralGlow
import org.example.project.ui.theme.CoralTint
import org.example.project.ui.theme.JetBlack
import org.example.project.ui.theme.PaperWhite
import org.example.project.ui.theme.Silver
import org.example.project.ui.theme.SoftSurface
import org.example.project.ui.util.TestTags
import org.example.project.ui.contract.BackendLogKind
import org.example.project.ui.contract.RegisterValue
import org.example.project.ui.state.ExecutionStatus
import org.example.project.ui.state.ProcessorUiState
import org.example.project.ui.state.UiLog

@Composable
fun PanelHeading(title: String, detail: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Spacer(Modifier.width(8.dp))
            Text(detail, color = BlueSlate, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun RegistersPanel(registers: List<RegisterValue>, modifier: Modifier = Modifier) {
    Column(modifier.background(PaperWhite).testTag(TestTags.REGISTERS)) {
        PanelHeading("Регистры")
        HorizontalDivider(color = Silver)
        if (registers.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Пока пусто",
                    Modifier.padding(24.dp),
                    color = BlueSlate,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            val midpoint = (registers.size + 1) / 2
            Row(Modifier.fillMaxSize()) {
                RegisterColumn(registers.take(midpoint), Modifier.weight(1f))
                VerticalDivider(color = Silver)
                RegisterColumn(registers.drop(midpoint), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RegisterColumn(registers: List<RegisterValue>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ИМЯ", Modifier.weight(0.24f), color = BlueSlate, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text("HEX", Modifier.weight(0.45f), color = BlueSlate, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text("INT", Modifier.weight(0.31f), color = BlueSlate, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        registers.forEach { register ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(if (register.changed) CoralTint else PaperWhite)
                    .padding(horizontal = 12.dp)
                    .testTag("${TestTags.REGISTER_PREFIX}${register.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    register.name,
                    Modifier.weight(0.24f),
                    color = JetBlack,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    register.hex,
                    Modifier.weight(0.45f),
                    color = JetBlack,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
                Text(
                    register.decimal,
                    Modifier.weight(0.31f),
                    color = JetBlack,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
fun MemoryPanel(output: String, modifier: Modifier = Modifier) {
    Column(modifier.background(PaperWhite)) {
        PanelHeading("Память")
        val scroll = rememberScrollState()
        LaunchedEffect(output) {
            scroll.scrollTo(scroll.maxValue)
        }
        SelectionContainer(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .testTag(TestTags.OUTPUT)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(
                text = output.ifEmpty { "Пока пусто" },
                color = if (output.isEmpty()) BlueSlate else JetBlack,
                fontFamily = if (output.isEmpty()) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = 14.sp,
                lineHeight = 22.sp,
            )
        }
    }
}


@Composable
fun InputPanel(
    state: ProcessorUiState,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val waiting = state.status == ExecutionStatus.WAITING_INPUT
    Column(modifier.background(PaperWhite)) {
        PanelHeading("Ввод")
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        if (state.inputPrompt != null) CoralTint else PaperWhite,
                        RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = if (state.inputPrompt != null) 12.dp else 0.dp)
                    .testTag(TestTags.INPUT_REQUEST),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    state.inputPrompt ?: "Пока пусто",
                    color = if (state.inputPrompt != null) JetBlack else BlueSlate,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f).testTag(TestTags.INPUT),
                    enabled = waiting,
                    singleLine = true,
                    label = { Text("Данные") },
                    placeholder = { Text("Например, 42") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BlueSlate,
                        unfocusedBorderColor = Silver,
                        focusedLabelColor = BlueSlate,
                        cursorColor = CoralGlow,
                        selectionColors = AppTextSelection,
                    ),
                )
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onSubmit,
                    modifier = Modifier.testTag(TestTags.SUBMIT_INPUT),
                    enabled = waiting && state.input.isNotEmpty(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralGlow,
                        contentColor = JetBlack,
                        disabledContainerColor = SoftSurface,
                        disabledContentColor = Silver,
                    ),
                ) {
                    Text("Передать")
                }
            }
        }
    }
}

@Composable
fun OutputPanel(output: String, modifier: Modifier = Modifier) {
    Column(modifier.background(PaperWhite)) {
        PanelHeading("Вывод")
        val scroll = rememberScrollState()
        LaunchedEffect(output) {
            scroll.scrollTo(scroll.maxValue)
        }
        SelectionContainer(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .testTag(TestTags.OUTPUT)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(
                text = output.ifEmpty { "Пока пусто" },
                color = if (output.isEmpty()) BlueSlate else JetBlack,
                fontFamily = if (output.isEmpty()) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = 14.sp,
                lineHeight = 22.sp,
            )
        }
    }
}

@Composable
fun EventLogPanel(logs: List<UiLog>, modifier: Modifier = Modifier) {
    Column(modifier.background(PaperWhite)) {
        PanelHeading("Журнал", if (logs.isEmpty()) null else logs.size.toString())
        val listState = rememberLazyListState()
        LaunchedEffect(logs.size) {
            if (logs.isNotEmpty()) {
                // Wait until newly appended lazy items have been composed and applied.
                withFrameNanos { }
                listState.scrollToItem(logs.lastIndex)
            }
        }

        if (logs.isEmpty()) {
            Text(
                "Пока пусто",
                Modifier.padding(16.dp).testTag(TestTags.LOGS),
                color = BlueSlate,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag(TestTags.LOGS),
            ) {
                items(logs, key = { it.id }) { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (entry.kind == BackendLogKind.ERROR) CoralTint else PaperWhite)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            entry.time.ifEmpty { "--:--:--" },
                            color = BlueSlate,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = when (entry.kind) {
                                BackendLogKind.INFO -> "I"
                                BackendLogKind.OUTPUT -> "O"
                                BackendLogKind.WARNING -> "W"
                                BackendLogKind.ERROR -> "E"
                            },
                            modifier = Modifier.width(14.dp),
                            textAlign = TextAlign.Center,
                            color = if (entry.kind == BackendLogKind.ERROR) CoralGlow else BlueSlate,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            entry.message,
                            color = if (entry.kind == BackendLogKind.INFO) BlueSlate else JetBlack,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
    }
}
