package org.example.project.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.project.ui.theme.BlueSlate
import org.example.project.ui.theme.CoralGlow
import org.example.project.ui.theme.CoralTint
import org.example.project.ui.theme.JetBlack
import org.example.project.ui.theme.PaperWhite
import org.example.project.ui.theme.Silver
import org.example.project.ui.theme.SoftSurface
import org.example.project.ui.util.TestTags

private val EditorLineHeight = 24.dp
private val EditorTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 15.sp,
    lineHeight = 24.sp,
    color = JetBlack,
)

@Composable
fun AssemblyEditor(
    source: String,
    onSourceChange: (String) -> Unit,
    readOnly: Boolean,
    currentLine: Int?,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val lineCount = remember(source) { source.lines().size }
    var focused by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .background(PaperWhite)
            .border(1.dp, if (focused) BlueSlate else Silver)
            .testTag(TestTags.EDITOR),
    ) {
        val editorMinHeight = maxHeight
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = editorMinHeight)
                .verticalScroll(scrollState),
        ) {
            Column(
                Modifier
                    .width(56.dp)
                    .fillMaxHeight()
                    .background(SoftSurface)
                    .padding(vertical = 0.dp),
            ) {
                repeat(lineCount) { index ->
                    val line = index + 1
                    Text(
                        text = line.toString(),
                        modifier = Modifier
                            .width(56.dp)
                            .height(EditorLineHeight)
                            .background(if (line == currentLine) CoralTint else SoftSurface)
                            .padding(end = 12.dp),
                        textAlign = TextAlign.End,
                        style = EditorTextStyle.copy(
                            color = if (line == currentLine) JetBlack else BlueSlate,
                            fontWeight = if (line == currentLine) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    )
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = editorMinHeight)
                    .drawBehind {
                        if (currentLine != null && currentLine in 1..lineCount) {
                            val top = (currentLine - 1) * EditorLineHeight.toPx()
                            drawRect(
                                color = CoralTint,
                                topLeft = Offset.Zero.copy(y = top),
                                size = Size(size.width, EditorLineHeight.toPx()),
                            )
                        }
                    },
            ) {
                BasicTextField(
                    value = source,
                    onValueChange = onSourceChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = editorMinHeight)
                        .padding(end = 16.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .testTag(TestTags.EDITOR_INPUT),
                    readOnly = readOnly,
                    textStyle = EditorTextStyle,
                    cursorBrush = SolidColor(CoralGlow),
                    visualTransformation = AssemblyHighlighting,
                )
            }
        }
    }
}

private object AssemblyHighlighting : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlightAssembly(text.text), OffsetMapping.Identity)
}

private fun highlightAssembly(source: String): AnnotatedString = buildAnnotatedString {
    append(source)

    Regex(";[^\\n]*").findAll(source).forEach { match ->
        addStyle(SpanStyle(color = BlueSlate), match.range.first, match.range.last + 1)
    }

    Regex("(?m)^\\s*[A-Za-z_][A-Za-z0-9_]*:").findAll(source).forEach { match ->
        addStyle(
            SpanStyle(color = JetBlack, fontWeight = FontWeight.SemiBold),
            match.range.first,
            match.range.last + 1,
        )
    }

    Regex("(?im)^\\s*(?:[A-Za-z_][A-Za-z0-9_]*:\\s*)?([A-Za-z][A-Za-z0-9]*)")
        .findAll(source)
        .forEach { match ->
            val opcode = match.groups[1] ?: return@forEach
            addStyle(
                SpanStyle(color = BlueSlate, fontWeight = FontWeight.SemiBold),
                opcode.range.first,
                opcode.range.last + 1,
            )
        }
}
