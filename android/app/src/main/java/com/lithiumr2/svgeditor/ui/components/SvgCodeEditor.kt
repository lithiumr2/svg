package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.editor.AutocompleteItem
import com.lithiumr2.svgeditor.editor.CodeFoldingEngine
import com.lithiumr2.svgeditor.editor.FoldRegion
import com.lithiumr2.svgeditor.editor.HexColorSpan
import com.lithiumr2.svgeditor.editor.SvgAutocomplete
import com.lithiumr2.svgeditor.editor.SvgCodeTools
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.editor.SvgSyntaxHighlightVisualTransformation
import com.lithiumr2.svgeditor.ui.theme.GrayPalette
import kotlin.math.roundToInt

// Editor de código SVG en Compose: mantiene OffsetMapping.Identity estricto para no romper el cursor
// y dibuja sobre el TextLayoutResult las muestras de color, el subrayado hexadecimal y el par de etiquetas.
@Composable
fun SvgCodeEditor(
    value: TextFieldValue,
    folds: List<FoldRegion>,
    foldedLines: Set<Int>,
    hexColors: List<HexColorSpan>,
    projectPalette: List<String>,
    searchMatches: List<TextRange>,
    activeSearchIndex: Int,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean,
    onValueChange: (TextFieldValue, Set<Int>?) -> Unit,
    onToggleFold: (Int) -> Unit,
    onClickHexColor: (HexColorSpan) -> Unit,
    onOpenColorPickerAt: (replaceRange: TextRange, initialHex: String) -> Unit,
    scrollToLineRequest: Pair<Int, Int>?,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var dismissedAutocompleteCursor by remember { mutableStateOf<Int?>(null) }

    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    // Proyecta solo las líneas visibles al plegar bloques (<g>, <defs>, #region)
    // sin alterar el texto real del documento ni perder contenido colapsado.
    val projection = remember(value.text, folds, foldedLines) {
        CodeFoldingEngine.buildLineModel(value.text, folds, foldedLines)
    }
    val latestProjection by rememberUpdatedState(projection)
    val latestFolds by rememberUpdatedState(folds)

    val visibleFieldValue = remember(value, projection) {
        if (!projection.hasActiveFolds) {
            value
        } else {
            TextFieldValue(
                text = projection.visibleText,
                selection = CodeFoldingEngine.fullSelectionToVisible(
                    value.text,
                    value.selection,
                    projection
                )
            )
        }
    }

    // Resalta el par apertura/cierre (<g> ↔ </g>, <defs> ↔ </defs>, <svg> ↔ </svg>) donde está el cursor.
    val matchingTagVisibleRanges = remember(value.text, value.selection, projection) {
        val pair = SvgCodeTools.findMatchingTagPair(value.text, value.selection.start) ?: return@remember emptyList()
        if (!projection.hasActiveFolds) {
            listOf(pair.first, pair.second)
        } else {
            listOf(
                CodeFoldingEngine.fullSelectionToVisible(value.text, pair.first, projection),
                CodeFoldingEngine.fullSelectionToVisible(value.text, pair.second, projection)
            ).filter { !it.collapsed }
        }
    }

    val visibleSearchMatches = remember(value.text, searchMatches, projection) {
        if (searchMatches.isEmpty()) {
            emptyList()
        } else if (!projection.hasActiveFolds) {
            searchMatches
        } else {
            searchMatches.map {
                CodeFoldingEngine.fullSelectionToVisible(value.text, it, projection)
            }.filter { !it.collapsed }
        }
    }

    // Recrea VisualTransformation solo cuando cambian resaltados activos; el texto permanece 1:1.
    val syntaxVisualTransformation = remember(
        matchingTagVisibleRanges,
        visibleSearchMatches,
        activeSearchIndex
    ) {
        SvgSyntaxHighlightVisualTransformation(
            matchingTagRanges = matchingTagVisibleRanges,
            searchMatches = visibleSearchMatches,
            activeSearchIndex = activeSearchIndex
        )
    }

    LaunchedEffect(value.selection.start, value.text) {
        if (dismissedAutocompleteCursor != null && dismissedAutocompleteCursor != value.selection.start) {
            dismissedAutocompleteCursor = null
        }
    }

    val autocomplete = remember(value.text, value.selection, projectPalette, dismissedAutocompleteCursor) {
        if (value.selection.collapsed && dismissedAutocompleteCursor != value.selection.start) {
            SvgAutocomplete.compute(value.text, value.selection.start, projectPalette)
        } else {
            null
        }
    }

    // Mapea rangos hexadecimales visibles para subrayarlos en el lienzo y mostrar su recuadro clicable.
    val visibleHexSpans = remember(hexColors, projection, value.text) {
        if (hexColors.isEmpty()) return@remember emptyList()
        val visibleLineNums = projection.visibleLines.associateBy { it.lineNumber }
        hexColors.mapNotNull { span ->
            val visEntry = visibleLineNums[span.line]
            if (visEntry == null) return@mapNotNull null
            val mapped = CodeFoldingEngine.fullSelectionToVisible(
                value.text,
                TextRange(span.startOffset, span.endOffset),
                projection
            )
            if (mapped.collapsed) return@mapNotNull null
            val color = SvgColorUtils.parseComposeColor(span.normalizedRgbaHex) ?: return@mapNotNull null
            Triple(span, mapped, color)
        }
    }

    val resolvedFontSize = fontSizeSp.coerceIn(11, 18)
    val resolvedLineHeightSp = resolvedFontSize + 7
    val density = LocalDensity.current
    val lineHeightPx = with(density) { resolvedLineHeightSp.sp.toPx() }
    val lineHeightDp = with(density) { resolvedLineHeightSp.sp.toDp() }

    // Calcula alturas reales por línea lógica para mantener alineados números y flechas incluso con Word Wrap activo.
    val wrappedRowMetrics = remember(projection, textLayoutResult, wordWrap, lineHeightPx) {
        val count = projection.visibleLines.size
        val starts = IntArray(count)
        var offset = 0
        for (i in 0 until count) {
            starts[i] = offset
            offset += projection.visibleLines[i].rawText.length + 1
        }
        val layout = textLayoutResult
        if (layout == null || !wordWrap || layout.lineCount == 0) {
            Pair(null as IntArray?, null as FloatArray?)
        } else {
            val layoutLen = layout.layoutInput.text.length
            val maxVisualLine = (layout.lineCount - 1).coerceAtLeast(0)
            val firstVisualLines = IntArray(count)
            val heightsPx = FloatArray(count)
            for (i in 0 until count) {
                val startOff = starts[i].coerceIn(0, layoutLen)
                val endOff = (starts[i] + projection.visibleLines[i].rawText.length).coerceIn(startOff, layoutLen)
                val lStart = layout.getLineForOffset(startOff).coerceIn(0, maxVisualLine)
                val lEnd = layout.getLineForOffset(endOff).coerceIn(lStart, maxVisualLine)
                firstVisualLines[i] = lStart
                heightsPx[i] = (layout.getLineBottom(lEnd) - layout.getLineTop(lStart)).coerceAtLeast(lineHeightPx)
            }
            Pair(firstVisualLines, heightsPx)
        }
    }

    LaunchedEffect(scrollToLineRequest) {
        val req = scrollToLineRequest ?: return@LaunchedEffect
        val visualIdx = projection.visibleLines.indexOfFirst { it.lineNumber >= req.first }
            .takeIf { it >= 0 } ?: 0
        val layout = textLayoutResult
        val mappedVisLine = wrappedRowMetrics.first?.getOrNull(visualIdx)
        val targetY = if (wordWrap && layout != null && mappedVisLine != null && mappedVisLine < layout.lineCount) {
            layout.getLineTop(mappedVisLine).toInt()
        } else {
            (visualIdx * lineHeightPx).toInt()
        }
        verticalScroll.animateScrollTo(targetY)
    }

    val activeLine = remember(value.text, value.selection) {
        val pos = value.selection.start.coerceIn(0, value.text.length)
        value.text.substring(0, pos).count { it == '\n' } + 1
    }

    fun applyCompletion(item: AutocompleteItem) {
        val ac = autocomplete ?: return
        if (item.opensColorPicker) {
            val existing = latestValue.text.substring(ac.replaceStart, ac.replaceEnd)
            val initHex = if (SvgColorUtils.normalizeToRgbaHex(existing) != null) {
                existing
            } else {
                projectPalette.firstOrNull() ?: "#E0E0E0"
            }
            onOpenColorPickerAt(TextRange(ac.replaceStart, ac.replaceEnd), initHex)
            return
        }
        val cur = latestValue
        val updated = buildString {
            append(cur.text.substring(0, ac.replaceStart))
            append(item.insertText)
            append(cur.text.substring(ac.replaceEnd))
        }
        val caret = (ac.replaceStart + item.insertText.length - item.cursorBackOffset)
            .coerceIn(0, updated.length)
        latestOnValueChange(TextFieldValue(text = updated, selection = TextRange(caret)), null)
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(GrayPalette.BgSurface)
    ) {
        if (showLineNumbers) {
            // Margen izquierdo con numeración sincronizada y pestañas de plegado estilo Godot 4 (⌄ / ›)
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 56.dp)
                    .background(GrayPalette.BgRoot)
                    .verticalScroll(verticalScroll)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                projection.visibleLines.forEachIndexed { idx, entry ->
                    val isActive = entry.lineNumber == activeLine
                    val rowHeightDp = wrappedRowMetrics.second?.getOrNull(idx)?.let { px ->
                        with(density) { px.toDp() }
                    } ?: lineHeightDp

                    Row(
                        modifier = Modifier
                            .height(rowHeightDp)
                            .background(if (isActive) GrayPalette.BgElevated else GrayPalette.BgRoot)
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier.height(lineHeightDp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Text(
                                text = entry.lineNumber.toString(),
                                color = if (isActive) GrayPalette.TextBright else GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = (resolvedFontSize - 2).coerceAtLeast(9).sp,
                                lineHeight = resolvedLineHeightSp.sp,
                                textAlign = TextAlign.End
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(lineHeightDp)
                                .then(
                                    if (entry.foldRegion != null) {
                                        Modifier.clickable { onToggleFold(entry.lineNumber) }
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (entry.foldRegion != null) {
                                val chevronColor = if (entry.isFolded) GrayPalette.TextBright else GrayPalette.TextSecondary
                                Canvas(modifier = Modifier.size(10.dp)) {
                                    val path = Path()
                                    if (entry.isFolded) {
                                        path.moveTo(size.width * 0.34f, size.height * 0.18f)
                                        path.lineTo(size.width * 0.72f, size.height * 0.50f)
                                        path.lineTo(size.width * 0.34f, size.height * 0.82f)
                                    } else {
                                        path.moveTo(size.width * 0.18f, size.height * 0.34f)
                                        path.lineTo(size.width * 0.50f, size.height * 0.72f)
                                        path.lineTo(size.width * 0.82f, size.height * 0.34f)
                                    }
                                    drawPath(
                                        path = path,
                                        color = chevronColor,
                                        style = Stroke(
                                            width = 1.6.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(GrayPalette.BorderSubtle)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val padPx = with(density) { 10.dp.toPx() }

            val scrollModifier = if (wordWrap) {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .padding(10.dp)
            } else {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .horizontalScroll(horizontalScroll)
                    .padding(10.dp)
            }

            Box(modifier = scrollModifier) {
                BasicTextField(
                    value = visibleFieldValue,
                    onValueChange = { nextVisible ->
                        val activeProjection = latestProjection
                        if (!activeProjection.hasActiveFolds) {
                            val smartNext = SvgCodeTools.applySmartEqualsInput(latestValue, nextVisible)
                            latestOnValueChange(smartNext, null)
                        } else {
                            val reconciled = CodeFoldingEngine.reconcileEdit(
                                activeProjection,
                                nextVisible.text
                            )
                            val nextFullProj = CodeFoldingEngine.buildLineModel(
                                reconciled.fullText,
                                latestFolds,
                                reconciled.nextFoldedLines
                            )
                            val mappedSel = CodeFoldingEngine.visibleSelectionToFull(
                                reconciled.fullText,
                                nextVisible.selection,
                                nextFullProj
                            )
                            val fullCandidate = TextFieldValue(
                                text = reconciled.fullText,
                                selection = mappedSel
                            )
                            val smartFull = SvgCodeTools.applySmartEqualsInput(latestValue, fullCandidate)
                            latestOnValueChange(smartFull, reconciled.nextFoldedLines)
                        }
                    },
                    modifier = (if (wordWrap) {
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    } else {
                        Modifier
                            .widthIn(min = 340.dp)
                            .focusRequester(focusRequester)
                    }).drawBehind {
                        // Dibuja un subrayado del color real justo debajo de cada código hex detectado.
                        val layout = textLayoutResult ?: return@drawBehind
                        val maxLen = layout.layoutInput.text.length
                        if (maxLen == 0) return@drawBehind
                        for ((_, visRange, color) in visibleHexSpans) {
                            if (visRange.min >= maxLen || visRange.max > maxLen || visRange.min >= visRange.max) {
                                continue
                            }
                            val firstBox = layout.getBoundingBox(visRange.min)
                            val lastBox = layout.getBoundingBox(visRange.max - 1)
                            if (kotlin.math.abs(firstBox.top - lastBox.top) < 2f) {
                                val lineY = firstBox.bottom - 1.5.dp.toPx()
                                drawRect(
                                    color = color.copy(alpha = 0.95f),
                                    topLeft = Offset(firstBox.left, lineY),
                                    size = Size(
                                        (lastBox.right - firstBox.left).coerceAtLeast(4f),
                                        2.dp.toPx()
                                    )
                                )
                            }
                        }
                    },
                    textStyle = TextStyle(
                        color = GrayPalette.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = resolvedFontSize.sp,
                        lineHeight = resolvedLineHeightSp.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    visualTransformation = syntaxVisualTransformation,
                    onTextLayout = { textLayoutResult = it }
                )
            }

            // Insignia clicable [···] al final de líneas plegadas y muestras de color reales por línea.
            val layout = textLayoutResult
            val effectiveScrollX = if (wordWrap) 0 else horizontalScroll.value
            val hexByLine = remember(visibleHexSpans) {
                visibleHexSpans.groupBy { it.first.line }
            }

            if (layout != null) {
                projection.visibleLines.forEachIndexed { visIdx, entry ->
                    val layoutLine = wrappedRowMetrics.first?.getOrNull(visIdx) ?: visIdx
                    if (layoutLine >= layout.lineCount) return@forEachIndexed
                    val lineHexes = hexByLine[entry.lineNumber].orEmpty()
                    if (!entry.isFolded && lineHexes.isEmpty()) return@forEachIndexed

                    val lineY = layout.getLineTop(layoutLine) + padPx + 2f - verticalScroll.value
                    if (lineY <= -lineHeightPx || lineY >= containerHeightPx) return@forEachIndexed

                    var nextX = layout.getLineRight(layoutLine) + padPx + 6f - effectiveScrollX

                    if (entry.isFolded) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(nextX.roundToInt(), lineY.roundToInt()) }
                                .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                                .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                .clickable { onToggleFold(entry.lineNumber) }
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "···",
                                color = GrayPalette.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                        nextX += with(density) { 30.dp.toPx() }
                    }

                    if (lineHexes.isNotEmpty()) {
                        val swatchesW = with(density) { (lineHexes.size * 18 + 6).dp.toPx() }
                        val clampedX = if (wordWrap) {
                            nextX.coerceIn(padPx, (containerWidthPx - swatchesW - 4f).coerceAtLeast(padPx))
                        } else {
                            nextX
                        }
                        Row(
                            modifier = Modifier
                                .offset { IntOffset(clampedX.roundToInt(), lineY.roundToInt()) },
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            lineHexes.forEach { (span, _, color) ->
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onClickHexColor(span) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    CheckerSwatch(
                                        color = color,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Menú flotante de predictor contextual (etiquetas, atributos y colores/valores)
            if (autocomplete != null && layout != null) {
                val visiblePos = visibleFieldValue.selection.start
                    .coerceIn(0, layout.layoutInput.text.length)
                val cursorRect = layout.getCursorRect(visiblePos)
                val popupW = with(density) { 232.dp.toPx() }
                val headerH = 22
                val popupH = with(density) { (autocomplete.items.size * 30 + headerH + 6).dp.toPx() }

                val rawX = cursorRect.left + padPx - effectiveScrollX
                val rawYBelow = cursorRect.bottom + padPx + 4f - verticalScroll.value
                val rawYAbove = cursorRect.top + padPx - popupH - 4f - verticalScroll.value

                val clampedX = rawX.coerceIn(4f, (containerWidthPx - popupW - 4f).coerceAtLeast(4f))
                val chosenY = if (rawYBelow + popupH <= containerHeightPx || rawYAbove < 4f) {
                    rawYBelow.coerceIn(4f, (containerHeightPx - popupH - 4f).coerceAtLeast(4f))
                } else {
                    rawYAbove
                }

                Column(
                    modifier = Modifier
                        .offset { IntOffset(clampedX.roundToInt(), chosenY.roundToInt()) }
                        .width(232.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(GrayPalette.BgRoot)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sugerencias SVG",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp
                        )
                        Text(
                            text = "×",
                            color = GrayPalette.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable { dismissedAutocompleteCursor = value.selection.start }
                                .padding(horizontal = 4.dp)
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                    autocomplete.items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clickable { applyCompletion(item) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val swatchColor = item.previewHex?.let { SvgColorUtils.parseComposeColor(it) }
                                if (swatchColor != null) {
                                    CheckerSwatch(color = swatchColor, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    text = item.label,
                                    color = GrayPalette.TextBright,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = item.kind,
                                color = GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                        if (idx < autocomplete.items.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                        }
                    }
                }
            }
        }
    }
}
