package com.lithiumr2.svgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.editor.SvgValidator
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.ui.components.ShortcutKeyboardBar
import com.lithiumr2.svgeditor.ui.components.SvgCodeEditor
import com.lithiumr2.svgeditor.ui.components.SvgPreviewPane
import com.lithiumr2.svgeditor.ui.components.SvgShortcut
import com.lithiumr2.svgeditor.ui.components.TopToolbar
import com.lithiumr2.svgeditor.ui.theme.GrayPalette
import kotlinx.coroutines.delay

@Composable
fun SvgEditorScreen(
    fileName: String,
    isDirty: Boolean,
    codeState: TextFieldValue,
    onCodeChange: (TextFieldValue) -> Unit,
    onNewFile: () -> Unit,
    onOpenFile: () -> Unit,
    onSaveFile: () -> Unit,
    onCopyCode: () -> Unit
) {
    var lastValidSvg by remember { mutableStateOf(SvgTemplates.STARTER_TEMPLATE) }
    var lastValidViewBox by remember { mutableStateOf(ViewBoxBounds()) }
    var validationError by remember { mutableStateOf<SvgValidationResult.Invalid?>(null) }

    var canvasBg by remember { mutableStateOf(CanvasBackground.DARK) }
    var showGrid by remember { mutableStateOf(false) }
    var microSizePx by remember { mutableIntStateOf(24) }
    var previewFraction by remember { mutableFloatStateOf(0.42f) }

    LaunchedEffect(codeState.text) {
        delay(100L)
        when (val result = SvgValidator.validate(codeState.text)) {
            is SvgValidationResult.Valid -> {
                lastValidSvg = result.svgCode
                lastValidViewBox = result.viewBox
                validationError = null
            }
            is SvgValidationResult.Invalid -> {
                validationError = result
            }
        }
    }

    fun insertShortcut(shortcut: SvgShortcut) {
        val text = codeState.text
        val start = codeState.selection.min.coerceIn(0, text.length)
        val end = codeState.selection.max.coerceIn(0, text.length)
        val updated = buildString {
            append(text.substring(0, start))
            append(shortcut.snippet)
            append(text.substring(end))
        }
        val caretPos = (start + shortcut.snippet.length - shortcut.cursorOffsetFromEnd)
            .coerceIn(0, updated.length)
        onCodeChange(
            TextFieldValue(
                text = updated,
                selection = TextRange(caretPos)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GrayPalette.BgRoot)
            .systemBarsPadding()
            .imePadding()
    ) {
        TopToolbar(
            fileName = fileName,
            isDirty = isDirty,
            viewBoxLabel = lastValidViewBox.label,
            onNew = onNewFile,
            onOpen = onOpenFile,
            onSave = onSaveFile,
            onCopy = onCopyCode
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
            val previewHeight = maxHeight * previewFraction

            Column(modifier = Modifier.fillMaxSize()) {
                SvgPreviewPane(
                    validSvg = lastValidSvg,
                    viewBox = lastValidViewBox,
                    validationError = validationError,
                    canvasBg = canvasBg,
                    showGrid = showGrid,
                    microSizePx = microSizePx,
                    onCycleBackground = { canvasBg = canvasBg.next() },
                    onToggleGrid = { showGrid = !showGrid },
                    onCycleMicroSize = {
                        microSizePx = when (microSizePx) {
                            16 -> 24
                            24 -> 32
                            else -> 16
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight)
                )

                // Draggable horizontal divider
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .background(GrayPalette.BgElevated)
                        .pointerInput(totalHeightPx) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                previewFraction = (previewFraction + dragAmount / totalHeightPx)
                                    .coerceIn(0.18f, 0.72f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.TopCenter),
                        thickness = 1.dp,
                        color = GrayPalette.BorderSubtle
                    )
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(3.dp)
                            .background(GrayPalette.TextMuted, RoundedCornerShape(2.dp))
                    )
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        thickness = 1.dp,
                        color = GrayPalette.BorderSubtle
                    )
                }

                SvgCodeEditor(
                    value = codeState,
                    onValueChange = onCodeChange,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        ShortcutKeyboardBar(onInsert = ::insertShortcut)
    }
}
