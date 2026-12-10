package com.lithiumr2.svgeditor.editor

data class AutocompleteItem(
    val label: String,
    val insertText: String,
    val cursorBackOffset: Int = 0,
    val kind: String,
    val previewHex: String? = null,
    val opensColorPicker: Boolean = false
)

data class AutocompleteResult(
    val replaceStart: Int,
    val replaceEnd: Int,
    val items: List<AutocompleteItem>
)

// Predictor contextual para SVG:
// - Etiquetas tras '<' en formato multilínea respetando la sangría de la línea actual y ordenadas según la etiqueta padre.
// - Etiquetas de cierre '</' según la pila XML abierta.
// - Atributos relevantes excluyendo los ya presentes en la etiqueta abierta.
// - Valores y colores del proyecto dentro de comillas abiertas.
object SvgAutocomplete {

    private data class ShapeTagSpec(
        val name: String,
        val attrs: List<String>
    )

    private val SHAPE_TAGS = listOf(
        ShapeTagSpec("rect", listOf("x=\"\"", "y=\"\"", "width=\"\"", "height=\"\"")),
        ShapeTagSpec("circle", listOf("cx=\"\"", "cy=\"\"", "r=\"\"")),
        ShapeTagSpec("ellipse", listOf("cx=\"\"", "cy=\"\"", "rx=\"\"", "ry=\"\"")),
        ShapeTagSpec("line", listOf("x1=\"\"", "y1=\"\"", "x2=\"\"", "y2=\"\"", "stroke=\"\"")),
        ShapeTagSpec("path", listOf("d=\"\"", "fill=\"none\"", "stroke=\"\"")),
        ShapeTagSpec("polygon", listOf("points=\"\"")),
        ShapeTagSpec("polyline", listOf("points=\"\"")),
        ShapeTagSpec("stop", listOf("offset=\"0%\"", "stop-color=\"\""))
    )

    private val DEFAULT_TAG_ORDER = listOf(
        "rect", "circle", "path", "g", "line", "ellipse", "polygon",
        "defs", "linearGradient", "radialGradient", "clipPath",
        "polyline", "text", "stop", "svg", "!-- #region"
    )

    private val DEFS_TAG_ORDER = listOf(
        "linearGradient", "radialGradient", "clipPath", "g",
        "rect", "circle", "path", "ellipse", "polygon", "polyline", "stop", "text", "!-- #region"
    )

    private val GRADIENT_TAG_ORDER = listOf(
        "stop", "!-- #region"
    )

    private val CLIPPATH_TAG_ORDER = listOf(
        "rect", "circle", "ellipse", "path", "polygon", "g", "!-- #region"
    )

    private val COMMON_ATTRS = listOf(
        "fill" to "fill=\"\"",
        "stroke" to "stroke=\"\"",
        "stroke-width" to "stroke-width=\"\"",
        "transform" to "transform=\"\"",
        "opacity" to "opacity=\"\"",
        "id" to "id=\"\"",
        "display" to "display=\"\"",
        "clip-path" to "clip-path=\"url(#)\""
    )

    private val TAG_ATTRS = mapOf(
        "svg" to listOf(
            "viewBox" to "viewBox=\"\"",
            "width" to "width=\"\"",
            "height" to "height=\"\"",
            "fill" to "fill=\"\"",
            "xmlns" to "xmlns=\"http://www.w3.org/2000/svg\""
        ),
        "rect" to listOf(
            "x" to "x=\"\"",
            "y" to "y=\"\"",
            "width" to "width=\"\"",
            "height" to "height=\"\"",
            "rx" to "rx=\"\"",
            "ry" to "ry=\"\""
        ),
        "circle" to listOf("cx" to "cx=\"\"", "cy" to "cy=\"\"", "r" to "r=\"\""),
        "ellipse" to listOf("cx" to "cx=\"\"", "cy" to "cy=\"\"", "rx" to "rx=\"\"", "ry" to "ry=\"\""),
        "line" to listOf(
            "x1" to "x1=\"\"",
            "y1" to "y1=\"\"",
            "x2" to "x2=\"\"",
            "y2" to "y2=\"\"",
            "stroke-linecap" to "stroke-linecap=\"\""
        ),
        "path" to listOf(
            "d" to "d=\"\"",
            "stroke-linecap" to "stroke-linecap=\"\"",
            "stroke-linejoin" to "stroke-linejoin=\"\"",
            "fill-rule" to "fill-rule=\"\""
        ),
        "polygon" to listOf("points" to "points=\"\""),
        "polyline" to listOf("points" to "points=\"\""),
        "g" to listOf("id" to "id=\"\"", "transform" to "transform=\"\"", "opacity" to "opacity=\"\""),
        "lineargradient" to listOf(
            "id" to "id=\"\"",
            "x1" to "x1=\"0%\"",
            "y1" to "y1=\"0%\"",
            "x2" to "x2=\"100%\"",
            "y2" to "y2=\"100%\""
        ),
        "radialgradient" to listOf(
            "id" to "id=\"\"",
            "cx" to "cx=\"50%\"",
            "cy" to "cy=\"50%\"",
            "r" to "r=\"50%\""
        ),
        "stop" to listOf(
            "offset" to "offset=\"\"",
            "stop-color" to "stop-color=\"\"",
            "stop-opacity" to "stop-opacity=\"\""
        ),
        "clippath" to listOf("id" to "id=\"\""),
        "text" to listOf(
            "x" to "x=\"\"",
            "y" to "y=\"\"",
            "font-size" to "font-size=\"\"",
            "text-anchor" to "text-anchor=\"\""
        )
    )

    private val COLOR_ATTRS = setOf("fill", "stroke", "stop-color")

    private val DEFAULT_COLOR_FALLBACKS = listOf(
        "#FFFFFF", "#E0E0E0", "#999999", "#666666", "#333333", "#141414"
    )

    private val VALUE_MAP = mapOf(
        "stroke-linecap" to listOf("round", "butt", "square"),
        "stroke-linejoin" to listOf("round", "miter", "bevel"),
        "fill-rule" to listOf("evenodd", "nonzero"),
        "display" to listOf("none", "inline"),
        "viewbox" to listOf("0 0 16 16", "0 0 24 24", "0 0 32 32", "0 0 64 64", "-50 -50 100 100"),
        "text-anchor" to listOf("start", "middle", "end"),
        "offset" to listOf("0%", "50%", "100%")
    )

    private val ATTR_NAME_REGEX = Regex("""(?:^|\s)([A-Za-z_][\w:-]*)\s*=""")

    private fun buildMultilineTag(spec: ShapeTagSpec, lineIndent: String): AutocompleteItem {
        val insert = buildString {
            append(spec.name)
            for (attr in spec.attrs) {
                append('\n').append(lineIndent).append(attr)
            }
            append('\n').append(lineIndent).append("/>")
        }
        val firstEmpty = insert.indexOf("\"\"")
        val backOffset = if (firstEmpty >= 0) insert.length - (firstEmpty + 1) else 0
        return AutocompleteItem(spec.name, insert, backOffset, "tag")
    }

    private fun buildTagItem(name: String, lineIndent: String): AutocompleteItem? {
        val shape = SHAPE_TAGS.firstOrNull { it.name == name }
        if (shape != null) return buildMultilineTag(shape, lineIndent)

        return when (name) {
            "g" -> {
                val insert = "g id=\"\">\n${lineIndent}  \n${lineIndent}</g>"
                val firstEmpty = insert.indexOf("\"\"")
                AutocompleteItem("g", insert, insert.length - (firstEmpty + 1), "tag")
            }
            "defs" -> {
                val tail = "\n${lineIndent}</defs>"
                AutocompleteItem("defs", "defs>\n${lineIndent}  $tail", tail.length, "tag")
            }
            "clipPath" -> {
                val tail = "\n${lineIndent}</clipPath>"
                AutocompleteItem("clipPath", "clipPath id=\"clip1\">\n${lineIndent}  $tail", tail.length, "tag")
            }
            "linearGradient" -> {
                val insert = buildString {
                    append("linearGradient id=\"grad1\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">\n")
                    append(lineIndent).append("  <stop offset=\"0%\" stop-color=\"#e0e0e0\" />\n")
                    append(lineIndent).append("  <stop offset=\"100%\" stop-color=\"#404040\" />\n")
                    append(lineIndent).append("</linearGradient>")
                }
                val idIdx = insert.indexOf("grad1")
                AutocompleteItem("linearGradient", insert, insert.length - (idIdx + 5), "tag")
            }
            "radialGradient" -> {
                val insert = buildString {
                    append("radialGradient id=\"rgrad1\" cx=\"50%\" cy=\"50%\" r=\"50%\">\n")
                    append(lineIndent).append("  <stop offset=\"0%\" stop-color=\"#ffffff\" />\n")
                    append(lineIndent).append("  <stop offset=\"100%\" stop-color=\"#242424\" />\n")
                    append(lineIndent).append("</radialGradient>")
                }
                val idIdx = insert.indexOf("rgrad1")
                AutocompleteItem("radialGradient", insert, insert.length - (idIdx + 6), "tag")
            }
            "svg" -> {
                val tail = "\n${lineIndent}</svg>"
                AutocompleteItem(
                    "svg",
                    "svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">\n${lineIndent}  $tail",
                    tail.length,
                    "tag"
                )
            }
            "text" -> {
                val insert = "text\n${lineIndent}x=\"\"\n${lineIndent}y=\"\"\n${lineIndent}>\n${lineIndent}</text>"
                val firstEmpty = insert.indexOf("\"\"")
                AutocompleteItem("text", insert, insert.length - (firstEmpty + 1), "tag")
            }
            "!-- #region" -> {
                val tail = " -->\n${lineIndent}\n${lineIndent}<!-- #endregion -->"
                AutocompleteItem("!-- #region", "!-- #region $tail", tail.length, "region")
            }
            else -> null
        }
    }

    // Escanea etiquetas XML abiertas antes de '<' para conocer la jerarquía de contenedores padre.
    private fun findOpenTagStack(beforeLt: String): List<String> {
        val stack = ArrayList<String>()
        var i = 0
        val n = beforeLt.length
        while (i < n) {
            if (beforeLt[i] != '<') {
                i++
                continue
            }
            if (beforeLt.startsWith("<!--", i)) {
                val close = beforeLt.indexOf("-->", i + 4)
                i = if (close == -1) n else close + 3
                continue
            }
            if (i + 1 < n && (beforeLt[i + 1] == '?' || beforeLt[i + 1] == '!')) {
                val close = beforeLt.indexOf('>', i + 2)
                i = if (close == -1) n else close + 1
                continue
            }
            val start = i++
            var quote: Char? = null
            var foundClose = false
            while (i < n) {
                val ch = beforeLt[i]
                if (quote != null) {
                    if (ch == quote) quote = null
                } else if (ch == '"' || ch == '\'') {
                    quote = ch
                } else if (ch == '>') {
                    foundClose = true
                    i++
                    break
                }
                i++
            }
            if (!foundClose) break
            val raw = beforeLt.substring(start + 1, i - 1).trim()
            if (raw.isEmpty()) continue
            if (raw.startsWith("/")) {
                val closeName = raw.substring(1).trim().takeWhile { !it.isWhitespace() }
                if (closeName.isNotEmpty()) {
                    val idx = stack.indexOfLast { it.equals(closeName, ignoreCase = true) }
                    if (idx >= 0) {
                        while (stack.size > idx) stack.removeAt(stack.lastIndex)
                    }
                }
            } else if (!raw.endsWith("/")) {
                val openName = raw.takeWhile { !it.isWhitespace() && it != '/' }
                if (openName.isNotEmpty()) stack.add(openName)
            }
        }
        return stack
    }

    // Extrae el rango completo de la etiqueta abierta actual (<tag ... >) para no repetir atributos ya escritos.
    private fun extractOpenTagSpan(text: String, tagStartLt: Int): String {
        var i = tagStartLt + 1
        val n = text.length
        var quote: Char? = null
        while (i < n) {
            val ch = text[i]
            if (quote != null) {
                if (ch == quote) quote = null
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch == '>' || ch == '<') {
                break
            }
            i++
        }
        return text.substring(tagStartLt + 1, i)
    }

    fun compute(
        text: String,
        cursor: Int,
        projectPalette: List<String> = emptyList()
    ): AutocompleteResult? {
        val pos = cursor.coerceIn(0, text.length)
        val before = text.substring(0, pos)

        val lastLt = before.lastIndexOf('<')
        val lastGt = before.lastIndexOf('>')
        if (lastLt == -1 || lastLt < lastGt) return null

        val lastCommentOpen = before.lastIndexOf("<!--")
        val lastCommentClose = before.lastIndexOf("-->")
        if (lastCommentOpen != -1 && lastCommentOpen > lastCommentClose && lastLt != lastCommentOpen) {
            return null
        }

        val insideTag = before.substring(lastLt + 1)

        // 1. Etiqueta de cierre rápida tras '</' según la pila abierta
        if (insideTag.startsWith("/") && !insideTag.contains(' ') && !insideTag.contains('\n')) {
            val closePrefix = insideTag.substring(1).lowercase()
            val stack = findOpenTagStack(before.substring(0, lastLt))
            val candidates = stack.asReversed()
                .distinctBy { it.lowercase() }
                .filter { it.lowercase().startsWith(closePrefix) }
                .take(4)
                .map { tag ->
                    AutocompleteItem(
                        label = "</$tag>",
                        insertText = "/$tag>",
                        cursorBackOffset = 0,
                        kind = "tag"
                    )
                }
            if (candidates.isEmpty()) return null
            return AutocompleteResult(lastLt + 1, pos, candidates)
        }

        // 2. Sugerir etiquetas inmediatamente después de '<' en formato multilínea
        if (!insideTag.contains(' ') && !insideTag.contains('\n') && !insideTag.startsWith("/")) {
            val lineStart = before.lastIndexOf('\n', lastLt).let { if (it == -1) 0 else it + 1 }
            val lineIndent = before.substring(lineStart, lastLt).takeWhile { it == ' ' || it == '\t' }
            val prefix = insideTag.lowercase()
            val parentTag = findOpenTagStack(before.substring(0, lastLt)).lastOrNull()?.lowercase()
            val order = when (parentTag) {
                "defs" -> DEFS_TAG_ORDER
                "lineargradient", "radialgradient" -> GRADIENT_TAG_ORDER
                "clippath", "mask" -> CLIPPATH_TAG_ORDER
                else -> DEFAULT_TAG_ORDER
            }
            val matches = order
                .filter { it.lowercase().startsWith(prefix) }
                .take(10)
                .mapNotNull { buildTagItem(it, lineIndent) }
            if (matches.isEmpty()) return null
            return AutocompleteResult(lastLt + 1, pos, matches)
        }

        val tagNameMatch = Regex("""^([A-Za-z_][\w:-]*)\s+([\s\S]*)$""").find(insideTag) ?: return null
        val currentTag = tagNameMatch.groupValues[1].lowercase()
        val tail = tagNameMatch.groupValues[2]

        // 3. Sugerir valores dentro de comillas abiertas: attr="prefix
        val quoteMatch = Regex("""([A-Za-z_][\w:-]*)\s*=\s*(["'])([^"']*)$""").find(tail)
        if (quoteMatch != null) {
            val attrName = quoteMatch.groupValues[1].lowercase()
            val rawTyped = quoteMatch.groupValues[3]
            val typedVal = rawTyped.lowercase()
            val valStart = pos - rawTyped.length

            if (attrName in COLOR_ATTRS) {
                val baseCandidates = buildList {
                    add("none")
                    add("currentColor")
                    projectPalette.forEach { add(it) }
                    DEFAULT_COLOR_FALLBACKS.forEach { add(it) }
                }.distinctBy { it.lowercase() }

                val filtered = baseCandidates
                    .filter { it.lowercase().startsWith(typedVal) && it.lowercase() != typedVal }
                    .take(8)
                    .map { candidate ->
                        val isHex = candidate.startsWith("#")
                        AutocompleteItem(
                            label = candidate,
                            insertText = candidate,
                            cursorBackOffset = 0,
                            kind = if (isHex) "hex" else "val",
                            previewHex = if (isHex) candidate else null
                        )
                    }

                val pickerItem = AutocompleteItem(
                    label = "Color…",
                    insertText = rawTyped,
                    cursorBackOffset = 0,
                    kind = "color",
                    previewHex = if (rawTyped.startsWith("#")) rawTyped else null,
                    opensColorPicker = true
                )

                val items = (listOf(pickerItem) + filtered).take(9)
                return AutocompleteResult(valStart, pos, items)
            }

            val candidates = VALUE_MAP[attrName] ?: return null
            val matches = candidates
                .filter { it.lowercase().startsWith(typedVal) && it.lowercase() != typedVal }
                .take(8)
                .map { AutocompleteItem(it, it, 0, "val") }
            if (matches.isEmpty()) return null
            return AutocompleteResult(valStart, pos, matches)
        }

        // Evita disparar sugerencias de atributos si hay una comilla sin cerrar que no pertenece al patrón attr="
        var quoteChar: Char? = null
        for (ch in tail) {
            if (quoteChar == null && (ch == '"' || ch == '\'')) quoteChar = ch
            else if (quoteChar == ch) quoteChar = null
        }
        if (quoteChar != null) return null

        // 4. Sugerir atributos pertinentes al elemento abierto excluyendo los ya presentes
        val attrPrefixMatch = Regex("""(?:^|\s)([A-Za-z_][\w:-]*)$""").find(tail)
        val typedAttr = attrPrefixMatch?.groupValues?.get(1)?.lowercase() ?: ""
        val afterSpace = tail.isEmpty() || tail.last().isWhitespace()
        if (typedAttr.isEmpty() && !afterSpace) return null

        val fullTagSpan = extractOpenTagSpan(text, lastLt)
        val existingAttrs = ATTR_NAME_REGEX.findAll(fullTagSpan)
            .map { it.groupValues[1].lowercase() }
            .toSet()

        val pool = (TAG_ATTRS[currentTag].orEmpty() + COMMON_ATTRS).distinctBy { it.first }
        val matches = pool
            .filter { (name, _) ->
                val lower = name.lowercase()
                lower !in existingAttrs && (typedAttr.isEmpty() || lower.startsWith(typedAttr))
            }
            .take(10)
            .map { (name, snippet) ->
                val back = when {
                    snippet.endsWith("#)\"") -> 2
                    snippet.endsWith("\"\"") -> 1
                    else -> 0
                }
                AutocompleteItem(name, snippet, back, "attr")
            }
        if (matches.isEmpty()) return null
        return AutocompleteResult(pos - typedAttr.length, pos, matches)
    }
}
