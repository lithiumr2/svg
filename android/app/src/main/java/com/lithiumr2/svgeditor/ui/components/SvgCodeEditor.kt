package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.editor.SvgSyntaxVisualTransformation
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

@Composable
fun SvgCodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val visualTransformation = remember { SvgSyntaxVisualTransformation() }

    val lineCount = remember(value.text) {
        value.text.count { it == '\n' } + 1
    }
    val activeLine = remember(value.text, value.selection) {
        val pos = value.selection.start.coerceIn(0, value.text.length)
        value.text.substring(0, pos).count { it == '\n' } + 1
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(GrayPalette.BgRoot)
    ) {
        // Line numbers gutter
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = 38.dp)
                .background(GrayPalette.BgSurface)
                .verticalScroll(verticalScroll)
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.End
        ) {
            for (line in 1..lineCount) {
                Text(
                    text = line.toString(),
                    color = if (line == activeLine) GrayPalette.TextPrimary else GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.End
                )
            }
        }

        // Editable syntax-highlighted SVG text
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(verticalScroll)
                .horizontalScroll(horizontalScroll)
                .padding(10.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.widthIn(min = 300.dp),
                textStyle = TextStyle(
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                ),
                cursorBrush = SolidColor(GrayPalette.TextBright),
                visualTransformation = visualTransformation
            )
        }
    }
}
