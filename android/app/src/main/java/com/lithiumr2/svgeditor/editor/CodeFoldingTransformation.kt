package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

data class VisibleLineEntry(
    val lineNumber: Int,
    val foldRegion: FoldRegion?,
    val isFolded: Boolean
)

data class FoldedProjection(
    val visibleLines: List<VisibleLineEntry>,
    val transformedText: TransformedText
)

object CodeFoldingEngine {

    // Calcula las líneas visibles y construye una proyección VisualTransformation con
    // OffsetMapping estrictamente monótono para no alterar el texto real del archivo.
    fun buildProjection(
        source: String,
        folds: List<FoldRegion>,
        foldedStartLines: Set<Int>
    ): FoldedProjection {
        val highlighted = SvgSyntaxHighlighter.highlight(source)
        val lineCount = source.count { it == '\n' } + 1

        val foldByStart = HashMap<Int, FoldRegion>()
        for (f in folds) {
            if (!foldByStart.containsKey(f.startLine)) {
                foldByStart[f.startLine] = f
            }
        }

        // Resuelve intervalos activos sin solapamiento (si un bloque externo está plegado, absorbe los internos).
        val activeFolds = HashMap<Int, FoldRegion>()
        var skipUntil = 0
        for (line in 1..lineCount) {
            if (line <= skipUntil) continue
            val candidate = foldByStart[line]
            if (candidate != null && foldedStartLines.contains(line) && candidate.endLine > line) {
                activeFolds[line] = candidate
                skipUntil = candidate.endLine
            }
        }

        val visibleLines = ArrayList<VisibleLineEntry>(lineCount)
        if (activeFolds.isEmpty()) {
            for (line in 1..lineCount) {
                visibleLines.add(VisibleLineEntry(line, foldByStart[line], false))
            }
            return FoldedProjection(
                visibleLines = visibleLines,
                transformedText = TransformedText(highlighted, OffsetMapping.Identity)
            )
        }

        // Calcula inicio y fin (antes del '\n') de cada línea 1-based.
        val lineStarts = IntArray(lineCount + 1)
        val lineEnds = IntArray(lineCount + 1)
        var currentLine = 1
        lineStarts[1] = 0
        for (idx in source.indices) {
            if (source[idx] == '\n') {
                lineEnds[currentLine] = idx
                currentLine++
                lineStarts[currentLine] = idx + 1
            }
        }
        lineEnds[currentLine] = source.length

        val builder = AnnotatedString.Builder()
        val origToTrans = IntArray(source.length + 1)
        val transToOrigList = ArrayList<Int>(source.length + 32)
        transToOrigList.add(0)

        var line = 1
        while (line <= lineCount) {
            val fold = activeFolds[line]
            if (fold == null) {
                visibleLines.add(VisibleLineEntry(line, foldByStart[line], false))
                val start = lineStarts[line]
                val endWithNewline = if (line < lineCount) lineEnds[line] + 1 else lineEnds[line]
                for (origIdx in start until endWithNewline) {
                    origToTrans[origIdx] = builder.length
                    builder.append(highlighted.subSequence(origIdx, origIdx + 1))
                    transToOrigList.add(origIdx + 1)
                }
                origToTrans[endWithNewline] = builder.length
                line++
            } else {
                val endLine = fold.endLine.coerceAtMost(lineCount)
                visibleLines.add(VisibleLineEntry(line, fold, true))

                val start = lineStarts[line]
                val lineEnd = lineEnds[line]
                for (origIdx in start until lineEnd) {
                    origToTrans[origIdx] = builder.length
                    builder.append(highlighted.subSequence(origIdx, origIdx + 1))
                    transToOrigList.add(origIdx + 1)
                }

                val summary = " … (${endLine - line}L)"
                val summaryStart = builder.length
                builder.append(summary)
                builder.addStyle(
                    SpanStyle(color = Color(0xFF90A4AE), background = Color(0xFF242424)),
                    summaryStart,
                    builder.length
                )
                for (k in summary.indices) {
                    transToOrigList.add(lineEnd)
                }

                // Los caracteres ocultos del bloque plegado mapean al final del marcador visual.
                val hiddenEnd = lineEnds[endLine]
                for (origIdx in lineEnd..hiddenEnd) {
                    origToTrans[origIdx] = builder.length
                }

                if (endLine < lineCount) {
                    origToTrans[hiddenEnd] = builder.length
                    builder.append('\n')
                    transToOrigList.add(hiddenEnd + 1)
                    origToTrans[hiddenEnd + 1] = builder.length
                }
                line = endLine + 1
            }
        }
        origToTrans[source.length] = builder.length

        val transToOrig = transToOrigList.toIntArray()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, origToTrans.lastIndex)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToOrig[offset.coerceIn(0, transToOrig.lastIndex)]
            }
        }

        return FoldedProjection(
            visibleLines = visibleLines,
            transformedText = TransformedText(builder.toAnnotatedString(), mapping)
        )
    }
}

class CodeFoldingVisualTransformation(
    private val folds: List<FoldRegion>,
    private val foldedStartLines: Set<Int>
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return CodeFoldingEngine.buildProjection(text.text, folds, foldedStartLines).transformedText
    }
}
