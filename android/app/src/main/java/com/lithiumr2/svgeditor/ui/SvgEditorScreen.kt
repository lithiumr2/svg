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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.editor.SvgNativeBridge
import com.lithiumr2.svgeditor.editor.SvgTemplatePreset
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.editor.SvgValidator
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.ui.components.LayersSheet
import com.lithiumr2.svgeditor.ui.components.NewTemplateDialog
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
    onApplyTemplate: (SvgTemplatePreset) -> Unit,
    onOpenFile: () -> Unit,
    onSaveFile: () -> Unit,
    onCopyCode: () -> Unit
) {
    var lastValidSvg by remember { mutableStateOf(SvgTemplates.STARTER_TEMPLATE) }
    var lastValidViewBox by remember { mutableStateOf(ViewBoxBounds()) }
    var metrics by remember { mutableStateOf(SvgMetrics()) }
    var layers by remember { mutableStateOf<List<SvgLayerNode>>(emptyList()) }
    var validationError by remember { mutableStateOf<SvgValidationResult.Invalid?>(null) }

    var canvasBg by rememberSaveable { mutableStateOf(CanvasBackground.DARK) }
    var showGrid by rememberSaveable { mutableStateOf(false) }
    var previewFraction by rememberSaveable { mutableFloatStateOf(0.42f) }

    var showLayersSheet by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }
    var scrollRequestSeq by remember { mutableIntStateOf(0) }
    var scrollToLineRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val editorFocusRequester = remember { FocusRequester() }
    val latestCodeState by rememberUpdatedState(codeState)
    val latestOnCodeChange by rememberUpdatedState(onCodeChange)

    // Debounce de 100 ms sobre el texto actual: consulta el motor C++ (JNI)
    // y conserva el último SVG válido cuando el usuario está a mitad de una etiqueta.
    LaunchedEffect(codeState.text) {
        delay(100L)
        when (val result = SvgValidator.analyze(codeState.text)) {
            is SvgValidationResult.Valid -> {
                lastValidSvg = result.svgCode
                lastValidViewBox = result.viewBox
                metrics = result.metrics
                layers = result.layers
                validationError = null
            }
            is SvgValidationResult.Invalid -> {
                metrics = result.metrics
                layers = result.layers
                validationError = result
            }
        }
    }

    fun insertShortcut(shortcut: SvgShortcut) {
        val current = latestCodeState
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(0, text.length)
        val updated = buildString {
            append(text.substring(0, start))
            append(shortcut.snippet)
            append(text.substring(end))
        }
        val caretPos = (start + shortcut.snippet.length - shortcut.cursorOffsetFromEnd)
            .coerceIn(0, updated.length)
        latestOnCodeChange(
            TextFieldValue(
                text = updated,
                selection = TextRange(caretPos)
            )
        )
    }

    fun jumpToLine(lineNumber: Int) {
        val text = latestCodeState.text
        var currentLine = 1
        var offset = 0
        while (offset < text.length && currentLine < lineNumber) {
            if (text[offset] == '\n') currentLine++
            offset++
        }
        // Avanza sobre la indentación inicial para posicionar el cursor en '<'
        while (offset < text.length && text[offset] == ' ') {
            offset++
        }
        latestOnCodeChange(
            latestCodeState.copy(
                selection = TextRange(offset),
                composition = null
            )
        )
        scrollRequestSeq++
        scrollToLineRequest = lineNumber to scrollRequestSeq
        editorFocusRequester.requestFocus()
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
            onNew = { showNewDialog = true },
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
                    metrics = metrics,
                    validationError = validationError,
                    canvasBg = canvasBg,
                    showGrid = showGrid,
                    onCycleBackground = { canvasBg = canvasBg.next() },
                    onToggleGrid = { showGrid = !showGrid },
                    onFormatClick = {
                        val formatted = SvgNativeBridge.format(latestCodeState.text, minify = false)
                        latestOnCodeChange(
                            TextFieldValue(
                                text = formatted,
                                selection = TextRange(0)
                            )
                        )
                    },
                    onMinifyClick = {
                        val minified = SvgNativeBridge.format(latestCodeState.text, minify = true)
                        latestOnCodeChange(
                            TextFieldValue(
                                text = minified,
                                selection = TextRange(0)
                            )
                        )
                    },
                    onOpenLayers = { showLayersSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight)
                )

                // Divisor horizontal arrastrable (mantiene intacto el estado del editor)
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
                    scrollToLineRequest = scrollToLineRequest,
                    focusRequester = editorFocusRequester,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        ShortcutKeyboardBar(onInsert = ::insertShortcut)
    }

    if (showLayersSheet) {
        LayersSheet(
            layers = layers,
            onSelectLayer = { node ->
                showLayersSheet = false
                jumpToLine(node.startLine)
            },
            onToggleVisibility = { node ->
                val updated = SvgValidator.toggleLayerVisibility(latestCodeState.text, node.startLine)
                latestOnCodeChange(
                    TextFieldValue(
                        text = updated,
                        selection = TextRange(latestCodeState.selection.start.coerceAtMost(updated.length))
                    )
                )
            },
            onDuplicateLayer = { node ->
                val updated = SvgValidator.duplicateLayerBlock(
                    latestCodeState.text,
                    node.startLine,
                    node.endLine
                )
                latestOnCodeChange(
                    TextFieldValue(
                        text = updated,
                        selection = TextRange(latestCodeState.selection.start.coerceAtMost(updated.length))
                    )
                )
            },
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showNewDialog) {
        NewTemplateDialog(
            fileName = fileName,
            isDirty = isDirty,
            onConfirmTemplate = { preset ->
                showNewDialog = false
                onApplyTemplate(preset)
            },
            onDismiss = { showNewDialog = false }
        )
    }
}
