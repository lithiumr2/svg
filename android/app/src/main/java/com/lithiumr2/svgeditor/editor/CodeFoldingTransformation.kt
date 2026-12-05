package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.text.TextRange

data class VisibleLineEntry(
    val lineNumber: Int,
    val rawText: String,
    val foldRegion: FoldRegion?,
    val isFolded: Boolean,
    val hiddenLineCount: Int = 0,
    val hiddenLines: List<String> = emptyList()
)

data class LineFoldProjection(
    val visibleLines: List<VisibleLineEntry>,
    val visibleText: String,
    val hasActiveFolds: Boolean
)

data class ReconciledEditResult(
    val fullText: String,
    val nextFoldedLines: Set<Int>
)

object CodeFoldingEngine {

    private val STRUCTURAL_FOLD_TAGS = setOf(
        "g", "defs", "symbol", "clippath", "mask", "pattern",
        "lineargradient", "radialgradient", "marker", "style", "switch", "a"
    )

    private fun isFoldAllowed(fold: FoldRegion): Boolean {
        if (fold.endLine <= fold.startLine) return false
        if (fold.kind == "region") return true
        val tagName = fold.label
            .removePrefix("<")
            .substringBefore(">")
            .substringBefore("#")
            .substringBefore(" ")
            .trim()
            .lowercase()
        // Nunca plegar la raíz <svg> ni primitivas sueltas; únicamente contenedores estructurales.
        return tagName in STRUCTURAL_FOLD_TAGS
    }

    // Construye el modelo de líneas visibles ocultando las líneas internas de cada bloque plegado
    // de forma independiente, sin acumular el archivo ni tocar el texto editable real.
    fun buildLineModel(
        source: String,
        folds: List<FoldRegion>,
        foldedStartLines: Set<Int>
    ): LineFoldProjection {
        val rawLines = source.split('\n')
        val lineCount = rawLines.size

        val foldByStart = HashMap<Int, FoldRegion>()
        for (f in folds) {
            if (isFoldAllowed(f) && f.startLine in 1..lineCount && !foldByStart.containsKey(f.startLine)) {
                foldByStart[f.startLine] = f
            }
        }

        val activeFolds = HashMap<Int, FoldRegion>()
        var skipUntil = 0
        for (line in 1..lineCount) {
            if (line <= skipUntil) continue
            val candidate = foldByStart[line]
            if (candidate != null && foldedStartLines.contains(line)) {
                activeFolds[line] = candidate
                skipUntil = candidate.endLine.coerceAtMost(lineCount)
            }
        }

        val visibleLines = ArrayList<VisibleLineEntry>(lineCount)
        if (activeFolds.isEmpty()) {
            for (i in rawLines.indices) {
                val lineNum = i + 1
                visibleLines.add(
                    VisibleLineEntry(
                        lineNumber = lineNum,
                        rawText = rawLines[i],
                        foldRegion = foldByStart[lineNum],
                        isFolded = false
                    )
                )
            }
            return LineFoldProjection(
                visibleLines = visibleLines,
                visibleText = source,
                hasActiveFolds = false
            )
        }

        var line = 1
        while (line <= lineCount) {
            val fold = activeFolds[line]
            if (fold == null) {
                visibleLines.add(
                    VisibleLineEntry(
                        lineNumber = line,
                        rawText = rawLines[line - 1],
                        foldRegion = foldByStart[line],
                        isFolded = false
                    )
                )
                line++
            } else {
                val endLine = fold.endLine.coerceIn(line, lineCount)
                val hidden = if (endLine > line) rawLines.subList(line, endLine).toList() else emptyList()
                visibleLines.add(
                    VisibleLineEntry(
                        lineNumber = line,
                        rawText = rawLines[line - 1],
                        foldRegion = fold,
                        isFolded = true,
                        hiddenLineCount = hidden.size,
                        hiddenLines = hidden
                    )
                )
                line = endLine + 1
            }
        }

        return LineFoldProjection(
            visibleLines = visibleLines,
            visibleText = visibleLines.joinToString("\n") { it.rawText },
            hasActiveFolds = true
        )
    }

    // Reconcilia la edición en vista plegada y recalcula los números de línea plegados
    // si se insertan o borran líneas encima de un bloque colapsado.
    fun reconcileEdit(
        projection: LineFoldProjection,
        nextVisibleText: String
    ): ReconciledEditResult {
        if (!projection.hasActiveFolds) {
            return ReconciledEditResult(nextVisibleText, emptySet())
        }

        val prevEntries = projection.visibleLines
        val nextLines = nextVisibleText.split('\n')

        if (nextLines.size == prevEntries.size) {
            val out = ArrayList<String>(prevEntries.size + 16)
            val keptFolded = LinkedHashSet<Int>()
            for (i in prevEntries.indices) {
                if (prevEntries[i].isFolded) {
                    keptFolded.add(out.size + 1)
                    out.add(nextLines[i])
                    out.addAll(prevEntries[i].hiddenLines)
                } else {
                    out.add(nextLines[i])
                }
            }
            return ReconciledEditResult(out.joinToString("\n"), keptFolded)
        }

        var prefix = 0
        while (prefix < prevEntries.size &&
            prefix < nextLines.size &&
            prevEntries[prefix].rawText == nextLines[prefix]
        ) {
            prefix++
        }

        var prevSuffix = prevEntries.lastIndex
        var nextSuffix = nextLines.lastIndex
        while (prevSuffix >= prefix &&
            nextSuffix >= prefix &&
            prevEntries[prevSuffix].rawText == nextLines[nextSuffix]
        ) {
            prevSuffix--
            nextSuffix--
        }

        val out = ArrayList<String>(nextLines.size + 16)
        val keptFolded = LinkedHashSet<Int>()

        for (i in 0 until prefix) {
            if (prevEntries[i].isFolded) {
                keptFolded.add(out.size + 1)
                out.add(nextLines[i])
                out.addAll(prevEntries[i].hiddenLines)
            } else {
                out.add(nextLines[i])
            }
        }

        for (j in prefix..nextSuffix) {
            out.add(nextLines[j])
        }
        // Si la edición tocó la línea de cabecera plegada, despliega ese bloque conservando sus líneas.
        for (i in prefix..prevSuffix) {
            if (prevEntries[i].isFolded) {
                out.addAll(prevEntries[i].hiddenLines)
            }
        }

        var pIdx = prevSuffix + 1
        var nIdx = nextSuffix + 1
        while (pIdx < prevEntries.size && nIdx < nextLines.size) {
            if (prevEntries[pIdx].isFolded) {
                keptFolded.add(out.size + 1)
                out.add(nextLines[nIdx])
                out.addAll(prevEntries[pIdx].hiddenLines)
            } else {
                out.add(nextLines[nIdx])
            }
            pIdx++
            nIdx++
        }

        return ReconciledEditResult(out.joinToString("\n"), keptFolded)
    }

    fun fullSelectionToVisible(
        fullText: String,
        fullRange: TextRange,
        projection: LineFoldProjection
    ): TextRange {
        if (!projection.hasActiveFolds) {
            val len = fullText.length
            return TextRange(fullRange.start.coerceIn(0, len), fullRange.end.coerceIn(0, len))
        }
        fun mapPos(offset: Int): Int {
            val clamped = offset.coerceIn(0, fullText.length)
            val before = fullText.substring(0, clamped)
            val targetLine = before.count { it == '\n' } + 1
            val lastNl = before.lastIndexOf('\n')
            val col = if (lastNl == -1) before.length else before.length - lastNl - 1

            var visOffset = 0
            for (entry in projection.visibleLines) {
                if (entry.lineNumber == targetLine) {
                    return (visOffset + col.coerceAtMost(entry.rawText.length))
                        .coerceIn(0, projection.visibleText.length)
                }
                if (entry.lineNumber > targetLine) {
                    return (visOffset - 1).coerceIn(0, projection.visibleText.length)
                }
                visOffset += entry.rawText.length + 1
            }
            return projection.visibleText.length
        }
        return TextRange(mapPos(fullRange.start), mapPos(fullRange.end))
    }

    fun visibleSelectionToFull(
        fullText: String,
        visibleRange: TextRange,
        projection: LineFoldProjection
    ): TextRange {
        if (!projection.hasActiveFolds) {
            val len = fullText.length
            return TextRange(visibleRange.start.coerceIn(0, len), visibleRange.end.coerceIn(0, len))
        }
        val visText = projection.visibleText
        val fullLines = fullText.split('\n')

        val lineStarts = IntArray(fullLines.size + 1)
        var acc = 0
        for (i in fullLines.indices) {
            lineStarts[i + 1] = acc
            acc += fullLines[i].length + 1
        }

        fun mapPos(visOffset: Int): Int {
            val clamped = visOffset.coerceIn(0, visText.length)
            val before = visText.substring(0, clamped)
            val visLineIdx = before.count { it == '\n' }
                .coerceIn(0, projection.visibleLines.lastIndex.coerceAtLeast(0))
            val lastNl = before.lastIndexOf('\n')
            val col = if (lastNl == -1) before.length else before.length - lastNl - 1
            val origLineNum = projection.visibleLines.getOrNull(visLineIdx)?.lineNumber ?: 1
            val origLineLen = fullLines.getOrNull(origLineNum - 1)?.length ?: 0
            val base = lineStarts.getOrElse(origLineNum) { 0 }
            return (base + col.coerceAtMost(origLineLen)).coerceIn(0, fullText.length)
        }

        return TextRange(mapPos(visibleRange.start), mapPos(visibleRange.end))
    }
}
