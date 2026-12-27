package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.abs
import kotlin.math.roundToInt

// Utilidades de edición XML, cursor/selección móvil, búsqueda, emparejamiento de etiquetas
// y transformación asistida de coordenadas para capas SVG.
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

    // Mueve el cursor izquierda/derecha sin alterar el texto y manteniendo la selección válida.
    fun moveCursorHorizontal(tfv: TextFieldValue, delta: Int): TextFieldValue {
        val text = tfv.text
        val base = if (tfv.selection.collapsed) {
            tfv.selection.start
        } else {
            if (delta < 0) tfv.selection.min else tfv.selection.max
        }
        val nextPos = if (tfv.selection.collapsed) {
            (base + delta).coerceIn(0, text.length)
        } else {
            base.coerceIn(0, text.length)
        }
        return tfv.copy(selection = TextRange(nextPos), composition = null)
    }

    // Mueve el cursor arriba/abajo conservando la columna cuando la línea destino lo permite.
    fun moveCursorVertical(tfv: TextFieldValue, lineDelta: Int): TextFieldValue {
        val text = tfv.text
        val caret = tfv.selection.start.coerceIn(0, text.length)
        val lines = text.split('\n')
        if (lines.isEmpty()) return tfv

        val lineStarts = IntArray(lines.size)
        var acc = 0
        for (i in lines.indices) {
            lineStarts[i] = acc
            acc += lines[i].length + 1
        }

        var curLine = 0
        for (i in lineStarts.indices) {
            if (lineStarts[i] <= caret) curLine = i else break
        }
        val curCol = caret - lineStarts[curLine]
        val targetLine = (curLine + lineDelta).coerceIn(0, lines.lastIndex)
        val targetCol = curCol.coerceAtMost(lines[targetLine].length)
        val nextOffset = (lineStarts[targetLine] + targetCol).coerceIn(0, text.length)
        return tfv.copy(selection = TextRange(nextOffset), composition = null)
    }

    // Selecciona la palabra, nombre de atributo (p. ej. stroke-width) o literal hexadecimal (#E04852) bajo el cursor.
    fun selectWordOrAttribute(tfv: TextFieldValue): TextFieldValue {
        val text = tfv.text
        if (text.isEmpty()) return tfv
        val pos = tfv.selection.start.coerceIn(0, text.length)

        fun isTokenChar(c: Char): Boolean =
            c.isLetterOrDigit() || c == '_' || c == '-' || c == ':' || c == '#' || c == '.'

        var anchor = pos
        if (anchor == text.length || !isTokenChar(text[anchor])) {
            if (anchor > 0 && isTokenChar(text[anchor - 1])) {
                anchor--
            } else {
                return tfv
            }
        }
        var start = anchor
        var end = anchor + 1
        while (start > 0 && isTokenChar(text[start - 1])) start--
        while (end < text.length && isTokenChar(text[end])) end++
        return tfv.copy(selection = TextRange(start, end), composition = null)
    }

    // Selecciona la línea actual completa donde está el cursor.
    fun selectCurrentLine(tfv: TextFieldValue): TextFieldValue {
        val text = tfv.text
        val caret = tfv.selection.start.coerceIn(0, text.length)
        val prevNl = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0))
        val lineStart = if (caret == 0 || prevNl == -1) 0 else prevNl + 1
        val nextNl = text.indexOf('\n', caret)
        val lineEnd = if (nextNl == -1) text.length else nextNl
        return tfv.copy(selection = TextRange(lineStart, lineEnd), composition = null)
    }

    // Expande progresivamente la selección: contenido entre comillas "..." -> con comillas -> etiqueta <...> -> bloque completo.
    fun expandSelection(tfv: TextFieldValue): TextFieldValue {
        val text = tfv.text
        if (text.isEmpty()) return tfv
        val selMin = tfv.selection.min.coerceIn(0, text.length)
        val selMax = tfv.selection.max.coerceIn(0, text.length)

        // 1. Buscar comillas envolventes "..." o '...'
        var quoteStart = -1
        var quoteChar: Char? = null
        var scan = 0
        while (scan < selMin) {
            val ch = text[scan]
            if (quoteChar == null) {
                if (ch == '"' || ch == '\'') {
                    quoteChar = ch
                    quoteStart = scan
                }
            } else if (ch == quoteChar) {
                quoteChar = null
                quoteStart = -1
            }
            scan++
        }
        if (quoteChar != null && quoteStart != -1) {
            val quoteEnd = text.indexOf(quoteChar, quoteStart + 1)
            if (quoteEnd != -1 && quoteEnd >= selMax) {
                val innerStart = quoteStart + 1
                if (selMin > innerStart || selMax < quoteEnd) {
                    return tfv.copy(selection = TextRange(innerStart, quoteEnd), composition = null)
                }
                if (selMin == innerStart && selMax == quoteEnd) {
                    return tfv.copy(selection = TextRange(quoteStart, quoteEnd + 1), composition = null)
                }
            }
        }

        // 2. Buscar la etiqueta XML <...> envolvente más cercana
        val openLt = text.lastIndexOf('<', (selMin - 1).coerceAtLeast(0))
        if (openLt != -1) {
            var q: Char? = null
            var i = openLt + 1
            var closeGt = -1
            while (i < text.length) {
                val ch = text[i]
                if (q != null) {
                    if (ch == q) q = null
                } else if (ch == '"' || ch == '\'') {
                    q = ch
                } else if (ch == '>') {
                    closeGt = i
                    break
                } else if (ch == '<') {
                    break
                }
                i++
            }
            if (closeGt != -1 && closeGt >= selMax) {
                val innerTagStart = openLt + 1
                if (selMin > innerTagStart || selMax < closeGt) {
                    return tfv.copy(selection = TextRange(innerTagStart, closeGt), composition = null)
                }
                if (selMin > openLt || selMax < closeGt + 1) {
                    return tfv.copy(selection = TextRange(openLt, closeGt + 1), composition = null)
                }
            }
        }

        // 3. Si ya cubre una etiqueta, expandir al bloque <tag>...</tag> emparejado o a toda la línea
        val pair = findMatchingTagPair(text, selMin)
        if (pair != null) {
            val blockStart = pair.first.start
            val blockEnd = pair.second.end
            if (selMin > blockStart || selMax < blockEnd) {
                return tfv.copy(selection = TextRange(blockStart, blockEnd), composition = null)
            }
        }

        return selectCurrentLine(tfv)
    }

    // Duplica la línea actual (o las líneas cubiertas por la selección) justo debajo.
    fun duplicateCurrentLine(tfv: TextFieldValue): TextFieldValue {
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
        fun lineOf(off: Int): Int {
            var idx = 0
            for (i in lineStarts.indices) {
                if (lineStarts[i] <= off) idx = i else break
            }
            return idx
        }
        val startLine = lineOf(selMin)
        var endLine = lineOf(selMax)
        if (selMax > selMin && endLine > startLine && lineStarts[endLine] == selMax) {
            endLine--
        }
        val block = lines.subList(startLine, endLine + 1).toList()
        val colInLine = (selMin - lineStarts[startLine]).coerceAtLeast(0)
        lines.addAll(endLine + 1, block)
        val updated = lines.joinToString("\n")

        var newLineOffset = 0
        for (i in 0..endLine) {
            newLineOffset += lines[i].length + 1
        }
        val targetCaret = (newLineOffset + colInLine.coerceAtMost(lines[endLine + 1].length))
            .coerceIn(0, updated.length)
        return TextFieldValue(text = updated, selection = TextRange(targetCaret))
    }

    // Toque inteligente: al escribir '=' tras un atributo dentro de una etiqueta abierta,
    // inserta automáticamente "" y sitúa el cursor en medio (attr="|").
    fun applySmartEqualsInput(prev: TextFieldValue, next: TextFieldValue): TextFieldValue {
        val pText = prev.text
        val nText = next.text
        if (nText.length != pText.length + 1) return next
        val caret = next.selection.start
        if (!next.selection.collapsed || caret <= 0 || caret > nText.length) return next
        if (nText[caret - 1] != '=') return next

        // Verificar que la diferencia respecto al texto previo sea exactamente la inserción de '='
        val insertedAt = caret - 1
        if (insertedAt > pText.length) return next
        if (pText.substring(0, insertedAt) != nText.substring(0, insertedAt)) return next
        if (pText.substring(insertedAt) != nText.substring(caret)) return next

        // Si ya hay una comilla inmediatamente después, no duplicar comillas
        val charAfter = nText.getOrNull(caret)
        if (charAfter == '"' || charAfter == '\'') return next

        val beforeEq = nText.substring(0, insertedAt)
        val lastLt = beforeEq.lastIndexOf('<')
        val lastGt = beforeEq.lastIndexOf('>')
        if (lastLt == -1 || lastLt < lastGt) return next

        // Verificar no estar dentro de comentario ni de una cadena entre comillas
        val insideTag = beforeEq.substring(lastLt + 1)
        if (insideTag.startsWith("!--") || insideTag.startsWith("?")) return next
        var activeQuote: Char? = null
        for (ch in insideTag) {
            if (activeQuote == null && (ch == '"' || ch == '\'')) {
                activeQuote = ch
            } else if (activeQuote == ch) {
                activeQuote = null
            }
        }
        if (activeQuote != null) return next

        // Confirmar que inmediatamente antes de '=' hay un nombre de atributo tras espacios o nombre de tag
        if (!Regex("""\s+[A-Za-z_][\w:-]*\s*$""").containsMatchIn(insideTag)) return next

        val updated = buildString(nText.length + 2) {
            append(nText, 0, caret)
            append("\"\"")
            append(nText, caret, nText.length)
        }
        return next.copy(text = updated, selection = TextRange(caret + 1), composition = null)
    }

    // Auto-indentación al pulsar Enter: conserva la sangría de la línea previa,
    // añade un nivel tras etiquetas de apertura '<tag>' y divide '><' entre apertura y cierre en 3 líneas.
    fun applySmartEnterIndent(
        prev: TextFieldValue,
        next: TextFieldValue,
        tabWidth: Int = 2
    ): TextFieldValue {
        if (next.composition != null) return next
        val pText = prev.text
        val nText = next.text
        if (nText.length != pText.length + 1) return next
        val caret = next.selection.start
        if (!next.selection.collapsed || caret <= 0 || caret > nText.length) return next
        if (nText[caret - 1] != '\n') return next

        val insertedAt = caret - 1
        if (insertedAt > pText.length) return next
        if (pText.substring(0, insertedAt) != nText.substring(0, insertedAt)) return next
        if (pText.substring(insertedAt) != nText.substring(caret)) return next

        val prevNl = nText.lastIndexOf('\n', (insertedAt - 1).coerceAtLeast(0))
        val prevLineStart = if (insertedAt == 0 || prevNl == -1) 0 else prevNl + 1
        val prevLine = nText.substring(prevLineStart, insertedAt)
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val trimmedBefore = prevLine.trimEnd()
        val indentUnit = " ".repeat(tabWidth.coerceIn(2, 4))

        val opensBody = trimmedBefore.endsWith(">") &&
            !trimmedBefore.endsWith("/>") &&
            !trimmedBefore.endsWith("-->") &&
            !trimmedBefore.endsWith("?>") &&
            !trimmedBefore.trimStart().startsWith("</")

        val afterCaret = nText.substring(caret)
        val trimmedAfterStart = afterCaret.trimStart { it == ' ' || it == '\t' }

        return if (opensBody && trimmedAfterStart.startsWith("</")) {
            val innerIndent = baseIndent + indentUnit
            val insertion = "$innerIndent\n$baseIndent"
            val updated = buildString(nText.length + insertion.length) {
                append(nText, 0, caret)
                append(insertion)
                append(trimmedAfterStart)
            }
            next.copy(text = updated, selection = TextRange(caret + innerIndent.length), composition = null)
        } else {
            val nextIndent = if (opensBody) baseIndent + indentUnit else baseIndent
            if (nextIndent.isEmpty()) return next
            val updated = buildString(nText.length + nextIndent.length) {
                append(nText, 0, caret)
                append(nextIndent)
                append(afterCaret)
            }
            next.copy(text = updated, selection = TextRange(caret + nextIndent.length), composition = null)
        }
    }

    // Encuentra el par de apertura/cierre (<tag ...> y </tag>) si el cursor está tocando alguno de los dos.
    // Devuelve los rangos de cabecera de apertura (<tag) y cierre (</tag>) para resaltado sutil.
    fun findMatchingTagPair(source: String, cursor: Int): Pair<TextRange, TextRange>? {
        if (source.isEmpty()) return null
        val pos = cursor.coerceIn(0, source.length)

        data class OpenTagFrame(
            val name: String,
            val openRange: TextRange,
            val headRange: TextRange
        )

        val stack = ArrayList<OpenTagFrame>()
        var i = 0
        val n = source.length

        while (i < n) {
            if (source[i] != '<') {
                i++
                continue
            }
            if (i + 3 < n && source.startsWith("<!--", i)) {
                val close = source.indexOf("-->", i + 4)
                i = if (close == -1) n else close + 3
                continue
            }
            if (i + 1 < n && source[i + 1] == '?') {
                val close = source.indexOf("?>", i + 2)
                i = if (close == -1) n else close + 2
                continue
            }
            if (i + 8 < n && source.startsWith("<![CDATA[", i)) {
                val close = source.indexOf("]]>", i + 9)
                i = if (close == -1) n else close + 3
                continue
            }

            val tagStart = i
            i++
            if (i >= n) break

            val isClosing = source[i] == '/'
            if (isClosing) i++

            val nameStart = i
            while (i < n && !source[i].isWhitespace() && source[i] != '>' && source[i] != '/') {
                i++
            }
            val name = source.substring(nameStart, i)
            val headEnd = i
            if (name.isEmpty()) continue

            var quote: Char? = null
            var selfClosing = false
            var closed = false
            while (i < n) {
                val ch = source[i]
                if (quote != null) {
                    if (ch == quote) quote = null
                } else {
                    if (ch == '"' || ch == '\'') {
                        quote = ch
                    } else if (ch == '/' && i + 1 < n && source[i + 1] == '>') {
                        selfClosing = true
                        closed = true
                        i += 2
                        break
                    } else if (ch == '>') {
                        closed = true
                        i++
                        break
                    } else if (ch == '<') {
                        break
                    }
                }
                i++
            }
            if (!closed) break

            val fullTagRange = TextRange(tagStart, i)
            val headRange = TextRange(tagStart, headEnd)

            if (isClosing) {
                val matchIdx = stack.indexOfLast { it.name == name }
                if (matchIdx != -1) {
                    val frame = stack.removeAt(matchIdx)
                    while (stack.size > matchIdx) stack.removeAt(stack.lastIndex)
                    val touchesOpen = pos in frame.openRange.start..frame.openRange.end
                    val touchesClose = pos in fullTagRange.start..fullTagRange.end
                    if (touchesOpen || touchesClose) {
                        return frame.headRange to fullTagRange
                    }
                }
            } else if (!selfClosing) {
                stack.add(OpenTagFrame(name, fullTagRange, headRange))
            }
        }
        return null
    }

    // Busca todas las coincidencias de texto en el documento activo para Buscar y Reemplazar.
    fun findAllMatches(source: String, query: String, matchCase: Boolean): List<TextRange> {
        if (query.isEmpty() || source.isEmpty()) return emptyList()
        val matches = ArrayList<TextRange>()
        var idx = 0
        while (idx <= source.length - query.length) {
            val found = source.indexOf(query, startIndex = idx, ignoreCase = !matchCase)
            if (found == -1) break
            matches.add(TextRange(found, found + query.length))
            idx = found + query.length.coerceAtLeast(1)
        }
        return matches
    }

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

        val openStart = if (node.startOffset in source.indices && source[node.startOffset] == '<') {
            node.startOffset
        } else {
            val lineStarts = ArrayList<Int>()
            lineStarts.add(0)
            for (i in source.indices) {
                if (source[i] == '\n') lineStarts.add(i + 1)
            }
            val lineIdx = (node.startLine - 1).coerceIn(0, lineStarts.lastIndex)
            source.indexOf('<', lineStarts[lineIdx])
        }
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
