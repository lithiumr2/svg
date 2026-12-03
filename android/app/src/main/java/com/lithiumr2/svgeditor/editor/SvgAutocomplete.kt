package com.lithiumr2.svgeditor.editor

data class AutocompleteItem(
    val label: String,
    val insertText: String,
    val cursorBackOffset: Int = 0,
    val kind: String
)

data class AutocompleteResult(
    val replaceStart: Int,
    val replaceEnd: Int,
    val items: List<AutocompleteItem>
)

object SvgAutocomplete {

    private val TAG_ITEMS = listOf(
        AutocompleteItem("svg", "svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">\n  \n</svg>", 7, "tag"),
        AutocompleteItem("g", "g id=\"\">\n  \n</g>", 9, "tag"),
        AutocompleteItem("path", "path d=\"\" fill=\"none\" stroke=\"#e0e0e0\" />", 31, "tag"),
        AutocompleteItem("rect", "rect x=\"\" y=\"\" width=\"\" height=\"\" />", 26, "tag"),
        AutocompleteItem("circle", "circle cx=\"\" cy=\"\" r=\"\" />", 18, "tag"),
        AutocompleteItem("ellipse", "ellipse cx=\"\" cy=\"\" rx=\"\" ry=\"\" />", 25, "tag"),
        AutocompleteItem("line", "line x1=\"\" y1=\"\" x2=\"\" y2=\"\" stroke=\"#e0e0e0\" />", 37, "tag"),
        AutocompleteItem("polygon", "polygon points=\"\" />", 4, "tag"),
        AutocompleteItem("polyline", "polyline points=\"\" />", 4, "tag"),
        AutocompleteItem("defs", "defs>\n  \n</defs>", 8, "tag"),
        AutocompleteItem("text", "text x=\"\" y=\"\"></text>", 13, "tag"),
        AutocompleteItem("!-- #region", "!-- #region  -->\n\n<!-- #endregion -->", 22, "region")
    )

    private val COMMON_ATTRS = listOf(
        "id" to "id=\"\"",
        "fill" to "fill=\"\"",
        "stroke" to "stroke=\"\"",
        "stroke-width" to "stroke-width=\"1.5\"",
        "opacity" to "opacity=\"\"",
        "display" to "display=\"none\"",
        "transform" to "transform=\"\""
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
        "g" to listOf("id" to "id=\"\"", "transform" to "transform=\"\"", "opacity" to "opacity=\"\"")
    )

    private val VALUE_MAP = mapOf(
        "fill" to listOf("none", "#ffffff", "#e0e0e0", "#999999", "#666666", "#333333", "#141414", "currentColor"),
        "stroke" to listOf("#ffffff", "#e0e0e0", "#999999", "#666666", "#333333", "none", "currentColor"),
        "stroke-linecap" to listOf("round", "butt", "square"),
        "stroke-linejoin" to listOf("round", "miter", "bevel"),
        "fill-rule" to listOf("evenodd", "nonzero"),
        "display" to listOf("none", "inline"),
        "viewbox" to listOf("0 0 16 16", "0 0 24 24", "0 0 32 32", "0 0 64 64")
    )

    // Analiza el contexto inmediato antes del cursor para sugerir etiquetas, atributos o valores.
    fun compute(text: String, cursor: Int): AutocompleteResult? {
        val pos = cursor.coerceIn(0, text.length)
        val before = text.substring(0, pos)

        val lastLt = before.lastIndexOf('<')
        val lastGt = before.lastIndexOf('>')
        if (lastLt == -1 || lastLt < lastGt) return null

        val insideTag = before.substring(lastLt + 1)

        // 1. Sugerir etiquetas justo después de '<' sin espacios aún
        if (!insideTag.contains(' ') && !insideTag.contains('\n') && !insideTag.startsWith("/")) {
            val prefix = insideTag.lowercase()
            val matches = TAG_ITEMS.filter { it.label.startsWith(prefix) }.take(6)
            if (matches.isEmpty()) return null
            return AutocompleteResult(lastLt + 1, pos, matches)
        }

        // Detecta nombre de etiqueta actual (<rect, <path, etc.)
        val tagNameMatch = Regex("""^([A-Za-z_][\w:-]*)\s+([\s\S]*)$""").find(insideTag) ?: return null
        val currentTag = tagNameMatch.groupValues[1].lowercase()
        val tail = tagNameMatch.groupValues[2]

        // 2. Sugerir valores dentro de comillas abiertas: attr="prefix
        val quoteMatch = Regex("""([A-Za-z_][\w:-]*)\s*=\s*(["'])([^"']*)$""").find(tail)
        if (quoteMatch != null) {
            val attrName = quoteMatch.groupValues[1].lowercase()
            val typedVal = quoteMatch.groupValues[3].lowercase()
            val candidates = VALUE_MAP[attrName] ?: return null
            val matches = candidates
                .filter { it.lowercase().startsWith(typedVal) && it.lowercase() != typedVal }
                .take(6)
                .map { AutocompleteItem(it, it, 0, "val") }
            if (matches.isEmpty()) return null
            val valStart = pos - quoteMatch.groupValues[3].length
            return AutocompleteResult(valStart, pos, matches)
        }

        // 3. Sugerir atributos contextuales según la etiqueta activa
        val attrPrefixMatch = Regex("""(?:^|\s)([A-Za-z_][\w:-]*)$""").find(tail) ?: return null
        val typedAttr = attrPrefixMatch.groupValues[1].lowercase()
        val pool = (TAG_ATTRS[currentTag].orEmpty() + COMMON_ATTRS).distinctBy { it.first }
        val matches = pool
            .filter { it.first.lowercase().startsWith(typedAttr) }
            .take(6)
            .map { (name, snippet) ->
                val back = if (snippet.endsWith("\"\"")) 1 else 0
                AutocompleteItem(name, snippet, back, "attr")
            }
        if (matches.isEmpty()) return null
        return AutocompleteResult(pos - typedAttr.length, pos, matches)
    }
}
