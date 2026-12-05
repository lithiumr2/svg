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

// Predictor contextual para SVG: etiquetas tras '<', atributos pertinentes al elemento abierto
// y valores/colores del proyecto dentro de fill="..." o stroke="...".
object SvgAutocomplete {

    private val TAG_ITEMS = listOf(
        AutocompleteItem("rect", "rect x=\"\" y=\"\" width=\"\" height=\"\" />", 26, "tag"),
        AutocompleteItem("circle", "circle cx=\"\" cy=\"\" r=\"\" />", 18, "tag"),
        AutocompleteItem("ellipse", "ellipse cx=\"\" cy=\"\" rx=\"\" ry=\"\" />", 25, "tag"),
        AutocompleteItem("line", "line x1=\"\" y1=\"\" x2=\"\" y2=\"\" stroke=\"#e0e0e0\" />", 37, "tag"),
        AutocompleteItem("polygon", "polygon points=\"\" />", 4, "tag"),
        AutocompleteItem("path", "path d=\"\" fill=\"none\" stroke=\"#e0e0e0\" />", 31, "tag"),
        AutocompleteItem("g", "g id=\"\">\n  \n</g>", 9, "tag"),
        AutocompleteItem("defs", "defs>\n  \n</defs>", 8, "tag"),
        AutocompleteItem(
            "linearGradient",
            "linearGradient id=\"grad1\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">\n  <stop offset=\"0%\" stop-color=\"#e0e0e0\" />\n  <stop offset=\"100%\" stop-color=\"#404040\" />\n</linearGradient>",
            142,
            "tag"
        ),
        AutocompleteItem("clipPath", "clipPath id=\"clip1\">\n  \n</clipPath>", 14, "tag"),
        AutocompleteItem("radialGradient", "radialGradient id=\"rgrad1\" cx=\"50%\" cy=\"50%\" r=\"50%\">\n  <stop offset=\"0%\" stop-color=\"#ffffff\" />\n  <stop offset=\"100%\" stop-color=\"#242424\" />\n</radialGradient>", 151, "tag"),
        AutocompleteItem("polyline", "polyline points=\"\" />", 4, "tag"),
        AutocompleteItem("stop", "stop offset=\"0%\" stop-color=\"#e0e0e0\" />", 4, "tag"),
        AutocompleteItem("svg", "svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">\n  \n</svg>", 7, "tag"),
        AutocompleteItem("text", "text x=\"\" y=\"\"></text>", 13, "tag"),
        AutocompleteItem("!-- #region", "!-- #region  -->\n\n<!-- #endregion -->", 22, "region")
    )

    private val COMMON_ATTRS = listOf(
        "fill" to "fill=\"\"",
        "stroke" to "stroke=\"\"",
        "stroke-width" to "stroke-width=\"1.5\"",
        "transform" to "transform=\"\"",
        "opacity" to "opacity=\"\"",
        "id" to "id=\"\"",
        "display" to "display=\"none\"",
        "clip-path" to "clip-path=\"url(#)\""
    )

    private val TAG_ATTRS = mapOf(
        "svg" to listOf("viewBox" to "viewBox=\"0 0 32 32\"", "width" to "width=\"\"", "height" to "height=\"\"", "fill" to "fill=\"none\"", "xmlns" to "xmlns=\"http://www.w3.org/2000/svg\""),
        "rect" to listOf("x" to "x=\"\"", "y" to "y=\"\"", "width" to "width=\"\"", "height" to "height=\"\"", "rx" to "rx=\"\"", "ry" to "ry=\"\""),
        "circle" to listOf("cx" to "cx=\"\"", "cy" to "cy=\"\"", "r" to "r=\"\""),
        "ellipse" to listOf("cx" to "cx=\"\"", "cy" to "cy=\"\"", "rx" to "rx=\"\"", "ry" to "ry=\"\""),
        "line" to listOf("x1" to "x1=\"\"", "y1" to "y1=\"\"", "x2" to "x2=\"\"", "y2" to "y2=\"\"", "stroke-linecap" to "stroke-linecap=\"round\""),
        "path" to listOf("d" to "d=\"\"", "stroke-linecap" to "stroke-linecap=\"round\"", "stroke-linejoin" to "stroke-linejoin=\"round\"", "fill-rule" to "fill-rule=\"evenodd\""),
        "polygon" to listOf("points" to "points=\"\""),
        "polyline" to listOf("points" to "points=\"\""),
        "g" to listOf("id" to "id=\"\"", "transform" to "transform=\"\"", "opacity" to "opacity=\"\""),
        "lineargradient" to listOf("id" to "id=\"\"", "x1" to "x1=\"0%\"", "y1" to "y1=\"0%\"", "x2" to "x2=\"100%\"", "y2" to "y2=\"100%\""),
        "radialgradient" to listOf("id" to "id=\"\"", "cx" to "cx=\"50%\"", "cy" to "cy=\"50%\"", "r" to "r=\"50%\""),
        "stop" to listOf("offset" to "offset=\"0%\"", "stop-color" to "stop-color=\"#e0e0e0\"", "stop-opacity" to "stop-opacity=\"1\""),
        "clippath" to listOf("id" to "id=\"\""),
        "text" to listOf("x" to "x=\"\"", "y" to "y=\"\"", "font-size" to "font-size=\"12\"", "text-anchor" to "text-anchor=\"middle\"")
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
        "text-anchor" to listOf("start", "middle", "end")
    )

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

        val insideTag = before.substring(lastLt + 1)

        // 1. Sugerir etiquetas inmediatamente después de '<'
        if (!insideTag.contains(' ') && !insideTag.contains('\n') && !insideTag.startsWith("/")) {
            val prefix = insideTag.lowercase()
            val matches = TAG_ITEMS.filter { it.label.lowercase().startsWith(prefix) }.take(8)
            if (matches.isEmpty()) return null
            return AutocompleteResult(lastLt + 1, pos, matches)
        }

        val tagNameMatch = Regex("""^([A-Za-z_][\w:-]*)\s+([\s\S]*)$""").find(insideTag) ?: return null
        val currentTag = tagNameMatch.groupValues[1].lowercase()
        val tail = tagNameMatch.groupValues[2]

        // 2. Sugerir valores dentro de comillas abiertas: attr="prefix
        val quoteMatch = Regex("""([A-Za-z_][\w:-]*)\s*=\s*(["'])([^"']*)$""").find(tail)
        if (quoteMatch != null) {
            val attrName = quoteMatch.groupValues[1].lowercase()
            val rawTyped = quoteMatch.groupValues[3]
            val typedVal = rawTyped.lowercase()
            val valStart = pos - rawTyped.length

            if (attrName in COLOR_ATTRS) {
                val baseCandidates = buildList {
                    if (attrName == "fill") {
                        add("none")
                        add("currentColor")
                    } else if (attrName == "stroke") {
                        add("none")
                        add("currentColor")
                    }
                    projectPalette.forEach { add(it) }
                    DEFAULT_COLOR_FALLBACKS.forEach { add(it) }
                }.distinctBy { it.lowercase() }

                val filtered = baseCandidates
                    .filter { it.lowercase().startsWith(typedVal) && it.lowercase() != typedVal }
                    .take(6)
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
                    label = "Elegir color…",
                    insertText = rawTyped,
                    cursorBackOffset = 0,
                    kind = "color",
                    previewHex = if (rawTyped.startsWith("#")) rawTyped else null,
                    opensColorPicker = true
                )

                val items = (listOf(pickerItem) + filtered).take(7)
                return AutocompleteResult(valStart, pos, items)
            }

            val candidates = VALUE_MAP[attrName] ?: return null
            val matches = candidates
                .filter { it.lowercase().startsWith(typedVal) && it.lowercase() != typedVal }
                .take(6)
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

        // 3. Sugerir atributos pertinentes al elemento abierto (al escribir o tras un espacio)
        val attrPrefixMatch = Regex("""(?:^|\s)([A-Za-z_][\w:-]*)$""").find(tail)
        val typedAttr = attrPrefixMatch?.groupValues?.get(1)?.lowercase() ?: ""
        val afterSpace = tail.isEmpty() || tail.last().isWhitespace()
        if (typedAttr.isEmpty() && !afterSpace) return null

        val pool = (TAG_ATTRS[currentTag].orEmpty() + COMMON_ATTRS).distinctBy { it.first }
        val matches = pool
            .filter { typedAttr.isEmpty() || it.first.lowercase().startsWith(typedAttr) }
            .take(7)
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
