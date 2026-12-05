package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.abs
import kotlin.math.roundToInt

// Utilidades de edición XML y transformación asistida de coordenadas para capas SVG.
object SvgCodeTools {

    private val DIRECT_SHIFT_ATTRS = mapOf(
        "circle" to Pair(listOf("cx"), listOf("cy")),
        "ellipse" to Pair(listOf("cx"), listOf("cy")),
        "rect" to Pair(listOf("x"), listOf("y")),
        "text" to Pair(listOf("x"), listOf("y")),
        "tspan" to Pair(listOf("x"), listOf("y")),
        "use" to Pair(listOf("x"), listOf("y")),
        "image" to Pair(listOf("x"), listOf("y")),
        "line" to Pair(listOf("x1", "x2"), listOf("y1", "y2"))
    )

    // Comenta o descomenta las líneas que cubren la selección actual usando <!-- ... -->
    // conservando la indentación original y una selección válida dentro de Compose.
    fun toggleCommentSelection(tfv: TextFieldValue): TextFieldValue {
        val text = tfv.text
        val lines = text.split('\n').toMutableList()
        if (lines.isEmpty()) return tfv

        val selMin = tfv.selection.min.coerceIn(0, text.length)
        val selMax = tfv.selection.max.coerceIn(0, text.length)

        val lineStarts = IntArray(lines.size)
        var acc = 0
        for (i in lines.indices) {
            lineStarts[i] = acc
            acc += lines[i].length + 1
        }

        fun lineForOffset(offset: Int): Int {
            var idx = 0
            for (i in lineStarts.indices) {
                if (lineStarts[i] <= offset) idx = i else break
            }
            return idx
        }

        val startLineIdx = lineForOffset(selMin)
        var endLineIdx = lineForOffset(selMax)
        if (selMax > selMin && endLineIdx > startLineIdx && lineStarts[endLineIdx] == selMax) {
            endLineIdx--
        }

        val slice = lines.subList(startLineIdx, endLineIdx + 1)
        val nonBlankIndices = slice.indices.filter { slice[it].isNotBlank() }

        if (nonBlankIndices.isEmpty()) {
            val indent = slice.firstOrNull()?.takeWhile { it == ' ' || it == '\t' } ?: ""
            lines[startLineIdx] = "$indent<!--  -->"
            val updated = lines.joinToString("\n")
            val caret = (lineStarts[startLineIdx] + indent.length + 5).coerceIn(0, updated.length)
            return TextFieldValue(updated, TextRange(caret))
        }

        val allLineCommented = nonBlankIndices.all { idx ->
            val trimmed = slice[idx].trim()
            trimmed.startsWith("<!--") && trimmed.endsWith("-->")
        }

        val firstNonBlank = slice[nonBlankIndices.first()].trimStart()
        val lastNonBlank = slice[nonBlankIndices.last()].trimEnd()
        val isBlockCommented =
            nonBlankIndices.size > 1 && firstNonBlank.startsWith("<!--") && lastNonBlank.endsWith("-->")

        if (allLineCommented) {
            for (relIdx in nonBlankIndices) {
                val raw = slice[relIdx]
                val indent = raw.takeWhile { it == ' ' || it == '\t' }
                val inner = raw.trim()
                    .removePrefix("<!--")
                    .removeSuffix("-->")
                    .trim()
                slice[relIdx] = if (inner.isEmpty()) "" else "$indent$inner"
            }
        } else if (isBlockCommented) {
            val fIdx = nonBlankIndices.first()
            val lIdx = nonBlankIndices.last()
            slice[fIdx] = slice[fIdx].replaceFirst(Regex("""<!--\s?"""), "")
            slice[lIdx] = slice[lIdx].replace(Regex("""\s?-->$"""), "")
        } else {
            for (relIdx in nonBlankIndices) {
                val raw = slice[relIdx]
                val indent = raw.takeWhile { it == ' ' || it == '\t' }
                val body = raw.substring(indent.length)
                slice[relIdx] = "$indent<!-- $body -->"
            }
        }

        val updated = lines.joinToString("\n")
        val newStart = lineStarts[startLineIdx].coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(newStart))
    }

    // Desplaza (dx, dy) editando atributos directos en primitivas geométricas (cx/cy, x/y, x1..y2)
    // o actualizando transform="translate(...)" en grupos <g> y trazos <path>.
    fun shiftLayerCoordinates(
        source: String,
        node: SvgLayerNode,
        dx: Float,
        dy: Float
    ): String {
        if (abs(dx) < 1e-5f && abs(dy) < 1e-5f) return source

        val lineStarts = ArrayList<Int>()
        lineStarts.add(0)
        for (i in source.indices) {
            if (source[i] == '\n') lineStarts.add(i + 1)
        }
        val lineIdx = (node.startLine - 1).coerceIn(0, lineStarts.lastIndex)
        val searchFrom = lineStarts[lineIdx]

        val openStart = source.indexOf('<', searchFrom)
        if (openStart == -1) return source

        var i = openStart + 1
        var quote: Char? = null
        while (i < source.length) {
            val ch = source[i]
            if (quote != null) {
                if (ch == quote) quote = null
            } else {
                if (ch == '"' || ch == '\'') quote = ch
                else if (ch == '>') {
                    i++
                    break
                }
            }
            i++
        }
        val rawTag = source.substring(openStart, i)
        val tagLower = node.tag.lowercase()

        val updatedTag = if (DIRECT_SHIFT_ATTRS.containsKey(tagLower)) {
            val (xAttrs, yAttrs) = DIRECT_SHIFT_ATTRS.getValue(tagLower)
            var mutated = rawTag
            if (abs(dx) >= 1e-5f) {
                xAttrs.forEach { attr -> mutated = shiftNumericAttr(mutated, attr, dx) }
            }
            if (abs(dy) >= 1e-5f) {
                yAttrs.forEach { attr -> mutated = shiftNumericAttr(mutated, attr, dy) }
            }
            mutated
        } else {
            upsertTranslateTransform(rawTag, dx, dy)
        }

        return buildString(source.length + 32) {
            append(source, 0, openStart)
            append(updatedTag)
            append(source, i, source.length)
        }
    }

    private fun shiftNumericAttr(tag: String, attrName: String, delta: Float): String {
        val attrRegex = Regex("""(\b${Regex.escape(attrName)}\s*=\s*)(["'])([^"']*)(["'])""")
        val match = attrRegex.find(tag)
        if (match != null) {
            val rawVal = match.groupValues[3].trim()
            val numMatch = Regex("""^(-?\d+(?:\.\d+)?)(.*)$""").find(rawVal) ?: return tag
            val currentVal = numMatch.groupValues[1].toFloatOrNull() ?: return tag
            val unitSuffix = numMatch.groupValues[2]
            val nextVal = formatNum(currentVal + delta) + unitSuffix
            val replacement = match.groupValues[1] + match.groupValues[2] + nextVal + match.groupValues[4]
            return tag.replaceRange(match.range, replacement)
        }
        val insertAttr = """ $attrName="${formatNum(delta)}""""
        return insertAttributeBeforeClose(tag, insertAttr)
    }

    private fun upsertTranslateTransform(tag: String, dx: Float, dy: Float): String {
        val transformRegex = Regex("""(\btransform\s*=\s*)(["'])([^"']*)(["'])""")
        val match = transformRegex.find(tag)
        if (match == null) {
            val attr = """ transform="translate(${formatNum(dx)}, ${formatNum(dy)})""""
            return insertAttributeBeforeClose(tag, attr)
        }

        val currentTransform = match.groupValues[3]
        val translateRegex = Regex("""translate\(\s*(-?\d+(?:\.\d+)?)(?:[\s,]+(-?\d+(?:\.\d+)?))?\s*\)""")
        val trMatch = translateRegex.find(currentTransform)
        val nextTransform = if (trMatch != null) {
            val oldX = trMatch.groupValues[1].toFloatOrNull() ?: 0f
            val oldY = trMatch.groupValues[2].toFloatOrNull() ?: 0f
            val nextX = formatNum(oldX + dx)
            val nextY = formatNum(oldY + dy)
            currentTransform.replaceRange(trMatch.range, "translate($nextX, $nextY)")
        } else {
            val prefix = "translate(${formatNum(dx)}, ${formatNum(dy)})"
            if (currentTransform.isBlank()) prefix else "$prefix $currentTransform"
        }

        val replacement = match.groupValues[1] + match.groupValues[2] + nextTransform + match.groupValues[4]
        return tag.replaceRange(match.range, replacement)
    }

    private fun insertAttributeBeforeClose(tag: String, attrSnippet: String): String {
        return when {
            tag.endsWith(" />") -> tag.dropLast(3) + attrSnippet + " />"
            tag.endsWith("/>") -> tag.dropLast(2) + attrSnippet + " />"
            tag.endsWith(">") -> tag.dropLast(1) + attrSnippet + ">"
            else -> tag + attrSnippet
        }
    }

    private fun formatNum(value: Float): String {
        val rounded = (value * 1000f).roundToInt() / 1000f
        return if (rounded % 1f == 0f) {
            rounded.toInt().toString()
        } else {
            rounded.toString().trimEnd('0').trimEnd('.')
        }
    }
}
