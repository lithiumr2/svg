package com.lithiumr2.svgeditor.editor

data class ViewBoxBounds(
    val minX: Float = 0f,
    val minY: Float = 0f,
    val width: Float = 32f,
    val height: Float = 32f
) {
    val label: String
        get() = "${fmt(minX)} ${fmt(minY)} ${fmt(width)} ${fmt(height)}"

    private fun fmt(v: Float): String {
        return if (v % 1f == 0f) v.toInt().toString() else v.toString()
    }
}

sealed interface SvgValidationResult {
    data class Valid(
        val svgCode: String,
        val viewBox: ViewBoxBounds,
        val metrics: SvgMetrics,
        val layers: List<SvgLayerNode>,
        val folds: List<FoldRegion>,
        val hexColors: List<HexColorSpan>
    ) : SvgValidationResult

    data class Invalid(
        val line: Int,
        val col: Int,
        val message: String,
        val metrics: SvgMetrics,
        val layers: List<SvgLayerNode>,
        val folds: List<FoldRegion>,
        val hexColors: List<HexColorSpan>
    ) : SvgValidationResult
}

object SvgValidator {

    private val STRUCTURAL_FOLD_TAGS = setOf(
        "g", "defs", "symbol", "clippath", "mask", "pattern",
        "lineargradient", "radialgradient", "marker", "style", "switch", "a"
    )

    // Permite alternar desde Configuración entre el núcleo nativo C++ (JNI) y el analizador Kotlin.
    fun analyze(raw: String, useNativeEngine: Boolean = true): SvgValidationResult {
        if (useNativeEngine) {
            val analysis = SvgNativeBridge.analyze(raw)
            return if (analysis.valid) {
                SvgValidationResult.Valid(
                    svgCode = raw.trim(),
                    viewBox = analysis.viewBox,
                    metrics = analysis.metrics,
                    layers = analysis.layers,
                    folds = analysis.folds,
                    hexColors = analysis.hexColors
                )
            } else {
                SvgValidationResult.Invalid(
                    line = analysis.errorLine,
                    col = analysis.errorCol,
                    message = analysis.errorMessage.ifBlank { "Sintaxis XML incompleta" },
                    metrics = analysis.metrics,
                    layers = analysis.layers,
                    folds = analysis.folds,
                    hexColors = analysis.hexColors
                )
            }
        }
        return analyzeKotlinFallback(raw)
    }

    fun scanHexColors(source: String, useNativeEngine: Boolean = true): List<HexColorSpan> {
        return if (useNativeEngine) {
            SvgNativeBridge.scanHexColors(source)
        } else {
            SvgColorUtils.scanHexColors(source)
        }
    }

    fun format(
        source: String,
        minify: Boolean,
        indentWidth: Int = 2,
        useNativeEngine: Boolean = true
    ): String {
        return if (useNativeEngine) {
            SvgNativeBridge.format(source, minify, indentWidth)
        } else {
            formatKotlinFallback(source, minify, indentWidth)
        }
    }

    fun cleanCopy(
        source: String,
        indentWidth: Int = 2,
        useNativeEngine: Boolean = true
    ): String {
        return if (useNativeEngine) {
            SvgNativeBridge.cleanCopy(source, indentWidth)
        } else {
            val withoutComments = Regex("""<!--[\s\S]*?-->""").replace(source, "")
            formatKotlinFallback(withoutComments, minify = false, indentWidth = indentWidth)
        }
    }

    private fun analyzeKotlinFallback(xml: String): SvgValidationResult {
        data class OpenFrame(
            val name: String,
            val line: Int,
            val col: Int,
            val nodeIdx: Int,
            val openTagEndOffset: Int,
            var hasChildElement: Boolean = false
        )
        data class RegionFrame(val startLine: Int, val label: String)

        val layers = ArrayList<SvgLayerNode>()
        val stack = ArrayList<OpenFrame>()
        val regionStack = ArrayList<RegionFrame>()
        val folds = ArrayList<FoldRegion>()

        var valid = true
        var errorLine = 1
        var errorCol = 1
        var errorMsg = ""
        var rootChecked = false
        var rootVb = ""
        var rootW = ""
        var rootH = ""

        var line = 1
        var col = 1
        var i = 0
        val n = xml.length

        fun adv() {
            if (xml[i] == '\n') {
                line++
                col = 1
            } else {
                col++
            }
            i++
        }

        fun fail(l: Int, c: Int, msg: String) {
            if (valid) {
                valid = false
                errorLine = l.coerceAtLeast(1)
                errorCol = c.coerceAtLeast(1)
                errorMsg = msg
            }
        }

        while (i < n) {
            if (xml[i] != '<') {
                adv()
                continue
            }
            if (i + 3 < n && xml.startsWith("<!--", i)) {
                val cLine = line
                val cCol = col
                val closePos = xml.indexOf("-->", i + 4)
                if (closePos == -1) {
                    fail(cLine, cCol, "Comentario XML sin cerrar")
                    break
                }
                val body = xml.substring(i + 4, closePos).trim()
                val lower = body.lowercase()
                if (lower.startsWith("#region")) {
                    val label = body.drop(7).trim()
                    regionStack.add(RegionFrame(cLine, if (label.isEmpty()) "#region" else "#region $label"))
                } else if (lower.startsWith("#endregion") && regionStack.isNotEmpty()) {
                    val rf = regionStack.removeAt(regionStack.lastIndex)
                    if (cLine > rf.startLine) {
                        folds.add(FoldRegion(rf.startLine, cLine, rf.label, "region"))
                    }
                }
                while (i < closePos + 3) adv()
                continue
            }
            if (i + 1 < n && xml[i + 1] == '?') {
                val pLine = line
                val pCol = col
                val closePos = xml.indexOf("?>", i + 2)
                if (closePos == -1) {
                    fail(pLine, pCol, "Declaracion <?xml?> sin cerrar")
                    break
                }
                while (i < closePos + 2) adv()
                continue
            }
            if (i + 8 < n && xml.startsWith("<![CDATA[", i)) {
                val cLine = line
                val cCol = col
                val closePos = xml.indexOf("]]>", i + 9)
                if (closePos == -1) {
                    fail(cLine, cCol, "Bloque CDATA sin cerrar")
                    break
                }
                while (i < closePos + 3) adv()
                continue
            }

            val tagStartOffset = i
            val tagStartLine = line
            val tagStartCol = col
            adv()
            if (i >= n) {
                fail(tagStartLine, tagStartCol, "Etiqueta incompleta al final")
                break
            }

            val isClosing = xml[i] == '/'
            if (isClosing) adv()

            val nameStart = i
            while (i < n && !xml[i].isWhitespace() && xml[i] != '>' && xml[i] != '/') adv()
            val tagName = xml.substring(nameStart, i)
            if (tagName.isEmpty()) {
                fail(tagStartLine, tagStartCol, "Nombre de etiqueta faltante")
                break
            }

            if (isClosing) {
                while (i < n && xml[i].isWhitespace()) adv()
                if (i < n && xml[i] != '>') {
                    fail(line, col, "Contenido inesperado en </$tagName>")
                }
                while (i < n && xml[i] != '>') adv()
                if (i >= n) {
                    fail(tagStartLine, tagStartCol, "Cierre </$tagName> sin '>'")
                    break
                }
                adv()
                if (stack.isEmpty()) {
                    fail(tagStartLine, tagStartCol, "Cierre inesperado </$tagName>")
                } else if (stack.last().name != tagName) {
                    fail(tagStartLine, tagStartCol, "Se esperaba </${stack.last().name}> antes de </$tagName>")
                } else {
                    val open = stack.removeAt(stack.lastIndex)
                    val innerText = if (!open.hasChildElement && tagStartOffset >= open.openTagEndOffset) {
                        Regex("""<!--[\s\S]*?-->""")
                            .replace(xml.substring(open.openTagEndOffset, tagStartOffset), "")
                            .trim()
                    } else {
                        ""
                    }
                    val closed = layers[open.nodeIdx].copy(
                        endLine = line,
                        closeTagStartOffset = tagStartOffset,
                        endOffset = i,
                        textContent = innerText
                    )
                    layers[open.nodeIdx] = closed
                    if (line > open.line && closed.tag.lowercase() in STRUCTURAL_FOLD_TAGS) {
                        val label = "<${closed.tag}${if (closed.id.isEmpty()) "" else "#${closed.id}"}>"
                        folds.add(FoldRegion(open.line, line, label, "tag"))
                    }
                }
                continue
            }

            var idAttr = ""
            var displayAttr = ""
            var vbAttr = ""
            var wAttr = ""
            var hAttr = ""
            var vbLine = tagStartLine
            var vbCol = tagStartCol
            var hasVbAttr = false
            val nodeAttrs = ArrayList<SvgAttribute>()
            val seenAttrs = HashSet<String>()
            var selfClosing = false
            var closedTag = false

            while (i < n) {
                val ch = xml[i]
                if (ch.isWhitespace()) {
                    adv()
                    continue
                }
                if (ch == '/' && i + 1 < n && xml[i + 1] == '>') {
                    selfClosing = true
                    closedTag = true
                    adv(); adv()
                    break
                }
                if (ch == '>') {
                    closedTag = true
                    adv()
                    break
                }
                if (ch == '<') {
                    fail(tagStartLine, tagStartCol, "Etiqueta <$tagName> sin cerrar")
                    break
                }
                val aStart = i
                val attrLine = line
                val attrCol = col
                while (i < n && !xml[i].isWhitespace() && xml[i] != '=' && xml[i] != '>' && xml[i] != '/' && xml[i] != '<') adv()
                val rawAttrName = xml.substring(aStart, i)
                val attrName = rawAttrName.lowercase()
                while (i < n && xml[i].isWhitespace()) adv()
                var attrVal = ""
                if (i < n && xml[i] == '=') {
                    adv()
                    while (i < n && xml[i].isWhitespace()) adv()
                    if (i < n && (xml[i] == '"' || xml[i] == '\'')) {
                        val q = xml[i]
                        val qLine = line
                        val qCol = col
                        adv()
                        val vStart = i
                        while (i < n && xml[i] != q) {
                            if (xml[i] == '<') {
                                fail(line, col, "Caracter '<' no permitido en '$rawAttrName'")
                            }
                            adv()
                        }
                        if (i >= n) {
                            fail(qLine, qCol, "Comilla sin cerrar en $attrName")
                            break
                        }
                        attrVal = xml.substring(vStart, i)
                        adv()
                    } else if (rawAttrName.isNotEmpty()) {
                        val valLine = line
                        val valCol = col
                        val vStart = i
                        while (i < n && !xml[i].isWhitespace() && xml[i] != '>' && xml[i] != '/' && xml[i] != '<') adv()
                        attrVal = xml.substring(vStart, i)
                        fail(
                            valLine,
                            valCol,
                            if (attrVal.isEmpty()) "Falta valor entre comillas en '$rawAttrName'"
                            else "Valor de '$rawAttrName' sin comillas"
                        )
                    }
                } else if (rawAttrName.isNotEmpty()) {
                    fail(attrLine, attrCol, "Atributo '$rawAttrName' sin '='")
                } else {
                    adv()
                }
                if (rawAttrName.isNotEmpty()) {
                    if (!seenAttrs.add(rawAttrName)) {
                        fail(attrLine, attrCol, "Atributo duplicado '$rawAttrName'")
                    }
                    nodeAttrs.add(SvgAttribute(rawAttrName, attrVal))
                    when (attrName) {
                        "id" -> idAttr = attrVal
                        "display" -> displayAttr = attrVal.trim().lowercase()
                        "viewbox" -> {
                            vbAttr = attrVal
                            vbLine = attrLine
                            vbCol = attrCol
                            hasVbAttr = true
                        }
                        "width" -> wAttr = attrVal
                        "height" -> hAttr = attrVal
                    }
                }
            }

            if (!closedTag) {
                fail(tagStartLine, tagStartCol, "Etiqueta <$tagName> sin cerrar")
                break
            }

            if (!rootChecked) {
                rootChecked = true
                if (!tagName.equals("svg", ignoreCase = true)) {
                    fail(tagStartLine, tagStartCol, "La raiz debe ser <svg>")
                } else {
                    rootVb = vbAttr
                    rootW = wAttr
                    rootH = hAttr
                    if (hasVbAttr) {
                        val vbErr = validateViewBoxStrictKotlin(vbAttr)
                        if (vbErr != null) fail(vbLine, vbCol, vbErr)
                    }
                }
            }

            val parentIdx = if (stack.isNotEmpty()) {
                stack[stack.lastIndex].hasChildElement = true
                stack[stack.lastIndex].nodeIdx
            } else {
                -1
            }

            val nodeIdx = layers.size
            val openEndOffset = i
            layers.add(
                SvgLayerNode(
                    tag = tagName,
                    id = idAttr,
                    startLine = tagStartLine,
                    endLine = line,
                    depth = stack.size,
                    hidden = displayAttr == "none",
                    selfClosing = selfClosing,
                    index = nodeIdx,
                    parentIndex = parentIdx,
                    startOffset = tagStartOffset,
                    endOffset = openEndOffset,
                    openTagEndOffset = openEndOffset,
                    closeTagStartOffset = -1,
                    multilineTag = line > tagStartLine,
                    textContent = "",
                    attributes = nodeAttrs
                )
            )
            if (!selfClosing) {
                stack.add(OpenFrame(tagName, tagStartLine, tagStartCol, nodeIdx, openEndOffset))
            }
        }

        if (valid && !rootChecked) {
            fail(1, 1, "Documento SVG vacío")
        } else if (valid && stack.isNotEmpty()) {
            fail(stack.last().line, stack.last().col, "Etiqueta <${stack.last().name}> sin cerrar")
        }

        folds.sortWith(compareBy<FoldRegion> { it.startLine }.thenByDescending { it.endLine })
        val viewBox = parseViewBoxKotlin(rootVb, rootW, rootH)
        val metrics = SvgMetrics(
            nodeCount = layers.size,
            lineCount = line,
            byteCount = xml.toByteArray(Charsets.UTF_8).size
        )
        val hexColors = SvgColorUtils.scanHexColors(xml)

        return if (valid) {
            SvgValidationResult.Valid(xml.trim(), viewBox, metrics, layers, folds, hexColors)
        } else {
            SvgValidationResult.Invalid(
                errorLine,
                errorCol,
                errorMsg.ifBlank { "Sintaxis XML incompleta" },
                metrics,
                layers,
                folds,
                hexColors
            )
        }
    }

    private fun parseViewBoxKotlin(vbAttr: String, wAttr: String, hAttr: String): ViewBoxBounds {
        if (vbAttr.isNotBlank()) {
            val parts = vbAttr.trim().split(Regex("""[\s,]+""")).mapNotNull { it.toFloatOrNull() }
            if (parts.size == 4 && parts[2] > 0f && parts[3] > 0f) {
                return ViewBoxBounds(parts[0], parts[1], parts[2], parts[3])
            }
        }
        val w = Regex("""-?\d+(?:\.\d+)?""").find(wAttr)?.value?.toFloatOrNull()
        val h = Regex("""-?\d+(?:\.\d+)?""").find(hAttr)?.value?.toFloatOrNull()
        if (w != null && h != null && w > 0f && h > 0f) {
            return ViewBoxBounds(0f, 0f, w, h)
        }
        return ViewBoxBounds()
    }

    private fun validateViewBoxStrictKotlin(vbAttr: String): String? {
        val trimmed = vbAttr.trim()
        if (trimmed.isEmpty()) return "Atributo viewBox vacio (espera 4 numeros)"
        val tokens = trimmed.split(Regex("""[\s,]+""")).filter { it.isNotEmpty() }
        val nums = ArrayList<Double>(tokens.size)
        for (tok in tokens) {
            val v = tok.toDoubleOrNull()
            if (v == null || !v.isFinite()) {
                return "Valor no numerico en viewBox: '$tok'"
            }
            nums.add(v)
        }
        if (nums.size != 4) return "viewBox requiere 4 numeros (minX minY ancho alto)"
        if (nums[2] <= 0.0 || nums[3] <= 0.0) {
            return "Ancho y alto de viewBox deben ser mayores que 0"
        }
        return null
    }

    private data class FormatToken(
        val kind: String,
        val normalized: String,
        val original: String,
        val isMultiline: Boolean
    )

    private fun formatTagPreservingMultiline(tok: FormatToken, baseIndent: String): String {
        if (!tok.isMultiline || (tok.kind != "open" && tok.kind != "self")) {
            return baseIndent + tok.normalized
        }
        val raw = tok.original
        if (raw.length < 2 || !raw.startsWith("<") || !raw.endsWith(">")) {
            return baseIndent + tok.normalized
        }
        var bodyEnd = raw.length - 1
        while (bodyEnd > 1 && raw[bodyEnd - 1].isWhitespace()) bodyEnd--
        val selfClosing = tok.kind == "self" && bodyEnd > 1 && raw[bodyEnd - 1] == '/'
        if (selfClosing) bodyEnd--

        var i = 1
        while (i < bodyEnd && raw[i].isWhitespace()) i++
        val nameStart = i
        while (i < bodyEnd && !raw[i].isWhitespace()) i++
        val tagName = raw.substring(nameStart, i)
        if (tagName.isEmpty()) return baseIndent + tok.normalized

        val attrs = ArrayList<String>()
        while (i < bodyEnd) {
            while (i < bodyEnd && raw[i].isWhitespace()) i++
            if (i >= bodyEnd) break
            val attr = StringBuilder()
            var q: Char? = null
            while (i < bodyEnd) {
                val c = raw[i]
                if (q != null) {
                    attr.append(c)
                    if (c == q) q = null
                    i++
                } else if (c == '"' || c == '\'') {
                    q = c
                    attr.append(c)
                    i++
                } else if (c.isWhitespace()) {
                    var look = i
                    while (look < bodyEnd && raw[look].isWhitespace()) look++
                    val keepTogether = (attr.isNotEmpty() && attr.last() == '=') ||
                        (look < bodyEnd && raw[look] == '=')
                    if (keepTogether && look < bodyEnd) {
                        i = look
                    } else {
                        break
                    }
                } else {
                    attr.append(c)
                    i++
                }
            }
            if (attr.isNotEmpty()) attrs.add(attr.toString())
        }

        if (attrs.isEmpty()) return baseIndent + tok.normalized

        return buildString {
            append(baseIndent).append('<').append(tagName)
            for (attr in attrs) {
                append('\n').append(baseIndent).append(attr)
            }
            append('\n').append(baseIndent).append(if (selfClosing) "/>" else ">")
        }
    }

    private fun formatKotlinFallback(source: String, minify: Boolean, indentWidth: Int): String {
        val tokens = ArrayList<FormatToken>()
        var i = 0
        val n = source.length
        while (i < n) {
            if (source[i] != '<') {
                val next = source.indexOf('<', i).let { if (it == -1) n else it }
                val txt = source.substring(i, next).trim()
                if (txt.isNotEmpty()) tokens.add(FormatToken("text", txt, txt, false))
                i = next
                continue
            }
            if (i + 3 < n && source.startsWith("<!--", i)) {
                val end = source.indexOf("-->", i + 4).let { if (it == -1) n else it + 3 }
                val cmt = source.substring(i, end)
                tokens.add(FormatToken("comment", cmt, cmt, false))
                i = end
                continue
            }
            if (i + 1 < n && source[i + 1] == '?') {
                val end = source.indexOf("?>", i + 2).let { if (it == -1) n else it + 2 }
                val pi = source.substring(i, end)
                tokens.add(FormatToken("pi", pi, pi, false))
                i = end
                continue
            }
            val start = i++
            var q: Char? = null
            while (i < n) {
                val c = source[i]
                if (q != null) {
                    if (c == q) q = null
                } else if (c == '"' || c == '\'') {
                    q = c
                } else if (c == '>') {
                    i++
                    break
                }
                i++
            }
            val orig = source.substring(start, i)
            val raw = normalizeTagWhitespace(orig)
            val kind = when {
                raw.startsWith("</") -> "close"
                raw.endsWith("/>") -> "self"
                else -> "open"
            }
            tokens.add(FormatToken(kind, raw, orig, orig.contains('\n')))
        }
        if (tokens.isEmpty()) return source
        if (minify) {
            return tokens.filter { it.kind != "comment" }
                .joinToString("") { tok ->
                    if (tok.kind == "self" && tok.normalized.endsWith(" />")) {
                        tok.normalized.dropLast(3) + "/>"
                    } else {
                        tok.normalized
                    }
                }
        }
        val unit = " ".repeat(if (indentWidth == 4) 4 else 2)
        val out = ArrayList<String>()
        var indent = 0
        var idx = 0
        while (idx < tokens.size) {
            val tok = tokens[idx]
            when (tok.kind) {
                "close" -> {
                    indent = (indent - 1).coerceAtLeast(0)
                    out.add(unit.repeat(indent) + tok.normalized)
                }
                "open" -> {
                    if (!tok.isMultiline &&
                        idx + 2 < tokens.size &&
                        tokens[idx + 1].kind == "text" &&
                        tokens[idx + 2].kind == "close"
                    ) {
                        out.add(
                            unit.repeat(indent) + tok.normalized + tokens[idx + 1].normalized + tokens[idx + 2].normalized
                        )
                        idx += 2
                    } else {
                        out.add(formatTagPreservingMultiline(tok, unit.repeat(indent)))
                        indent++
                    }
                }
                else -> out.add(formatTagPreservingMultiline(tok, unit.repeat(indent)))
            }
            idx++
        }
        return out.joinToString("\n")
    }

    private fun normalizeTagWhitespace(rawTag: String): String {
        val out = StringBuilder(rawTag.length)
        var quote: Char? = null
        var lastSpace = false
        for (ch in rawTag) {
            if (quote != null) {
                out.append(ch)
                if (ch == quote) quote = null
                continue
            }
            if (ch == '"' || ch == '\'') {
                quote = ch
                lastSpace = false
                out.append(ch)
                continue
            }
            if (ch.isWhitespace()) {
                if (!lastSpace && out.isNotEmpty()) {
                    out.append(' ')
                    lastSpace = true
                }
                continue
            }
            lastSpace = false
            out.append(ch)
        }
        val res = out.toString()
        return if (res.endsWith(" >")) res.dropLast(2) + ">" else res
    }

    fun toggleLayerVisibility(source: String, startLine: Int): String {
        val lines = source.split('\n').toMutableList()
        val idx = (startLine - 1).coerceIn(0, lines.lastIndex)
        val line = lines[idx]

        val displayRegex = Regex("""\s+display\s*=\s*("none"|'none')""", RegexOption.IGNORE_CASE)
        lines[idx] = if (displayRegex.containsMatchIn(line)) {
            displayRegex.replace(line, "")
        } else {
            when {
                line.contains("/>") -> line.replaceFirst("/>", """ display="none" />""")
                line.contains(">") -> line.replaceFirst(">", """ display="none">""")
                else -> line
            }
        }
        return lines.joinToString("\n")
    }

    fun duplicateLayerBlock(source: String, startLine: Int, endLine: Int): String {
        val lines = source.split('\n').toMutableList()
        val from = (startLine - 1).coerceIn(0, lines.lastIndex)
        val to = (endLine - 1).coerceIn(from, lines.lastIndex)
        val block = lines.subList(from, to + 1).toList()
        lines.addAll(to + 1, block)
        return lines.joinToString("\n")
    }
}
