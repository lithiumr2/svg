package com.lithiumr2.svgeditor.editor

// Especificación de un campo rápido ("estadística") mostrado dentro de la tarjeta de un bloque SVG.
data class BlockAttrSpec(
    val name: String,
    val label: String,
    val isColor: Boolean = false,
    val isWide: Boolean = false,
    val placeholder: String = ""
)

object SvgBlockTools {

    private val CONTAINER_TAGS = setOf(
        "svg", "g", "defs", "symbol", "clippath", "mask", "pattern",
        "lineargradient", "radialgradient", "marker", "switch", "a", "text"
    )

    private val TEXT_LEAF_TAGS = setOf("text", "tspan", "title", "desc")

    val ADDABLE_BLOCK_TAGS = listOf(
        "rect",
        "circle",
        "ellipse",
        "line",
        "polygon",
        "polyline",
        "path",
        "g",
        "text",
        "defs",
        "linearGradient",
        "stop",
        "clipPath",
        "use"
    )

    val EXTRA_ATTR_SUGGESTIONS = listOf(
        "id",
        "fill",
        "stroke",
        "stroke-width",
        "stroke-linecap",
        "stroke-linejoin",
        "opacity",
        "fill-opacity",
        "stroke-opacity",
        "transform",
        "rx",
        "ry",
        "display",
        "clip-path",
        "class"
    )

    fun isContainerTag(tag: String): Boolean = tag.lowercase() in CONTAINER_TAGS

    fun isTextLeafTag(tag: String): Boolean = tag.lowercase() in TEXT_LEAF_TAGS

    fun getPrimaryAttrsForTag(tag: String): List<BlockAttrSpec> {
        return when (tag.lowercase()) {
            "svg" -> listOf(
                BlockAttrSpec("viewBox", "viewBox", isWide = true, placeholder = "0 0 32 32"),
                BlockAttrSpec("width", "width", placeholder = "32"),
                BlockAttrSpec("height", "height", placeholder = "32"),
                BlockAttrSpec("id", "id", placeholder = "raiz")
            )
            "rect" -> listOf(
                BlockAttrSpec("x", "x", placeholder = "0"),
                BlockAttrSpec("y", "y", placeholder = "0"),
                BlockAttrSpec("width", "width", placeholder = "16"),
                BlockAttrSpec("height", "height", placeholder = "16"),
                BlockAttrSpec("rx", "rx", placeholder = "0"),
                BlockAttrSpec("ry", "ry", placeholder = "0"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "none"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "1")
            )
            "circle" -> listOf(
                BlockAttrSpec("cx", "cx", placeholder = "0"),
                BlockAttrSpec("cy", "cy", placeholder = "0"),
                BlockAttrSpec("r", "r", placeholder = "10"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "none"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "1")
            )
            "ellipse" -> listOf(
                BlockAttrSpec("cx", "cx", placeholder = "0"),
                BlockAttrSpec("cy", "cy", placeholder = "0"),
                BlockAttrSpec("rx", "rx", placeholder = "12"),
                BlockAttrSpec("ry", "ry", placeholder = "8"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "none"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "1")
            )
            "line" -> listOf(
                BlockAttrSpec("x1", "x1", placeholder = "0"),
                BlockAttrSpec("y1", "y1", placeholder = "0"),
                BlockAttrSpec("x2", "x2", placeholder = "16"),
                BlockAttrSpec("y2", "y2", placeholder = "16"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "2"),
                BlockAttrSpec("stroke-linecap", "linecap", placeholder = "round")
            )
            "polygon", "polyline" -> listOf(
                BlockAttrSpec("points", "points", isWide = true, placeholder = "0,0 16,0 8,16"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "none"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "1")
            )
            "path" -> listOf(
                BlockAttrSpec("d", "d", isWide = true, placeholder = "M 0 0 L 16 16"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "none"),
                BlockAttrSpec("stroke", "stroke", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stroke-width", "stroke-width", placeholder = "2")
            )
            "g" -> listOf(
                BlockAttrSpec("id", "id", placeholder = "grupo"),
                BlockAttrSpec("transform", "transform", isWide = true, placeholder = "translate(0 0)"),
                BlockAttrSpec("opacity", "opacity", placeholder = "1"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "")
            )
            "text", "tspan" -> listOf(
                BlockAttrSpec("x", "x", placeholder = "0"),
                BlockAttrSpec("y", "y", placeholder = "0"),
                BlockAttrSpec("font-size", "font-size", placeholder = "12"),
                BlockAttrSpec("text-anchor", "anchor", placeholder = "middle"),
                BlockAttrSpec("fill", "fill", isColor = true, placeholder = "#E0E0E0")
            )
            "lineargradient" -> listOf(
                BlockAttrSpec("id", "id", placeholder = "grad1"),
                BlockAttrSpec("x1", "x1", placeholder = "0%"),
                BlockAttrSpec("y1", "y1", placeholder = "0%"),
                BlockAttrSpec("x2", "x2", placeholder = "100%"),
                BlockAttrSpec("y2", "y2", placeholder = "0%")
            )
            "radialgradient" -> listOf(
                BlockAttrSpec("id", "id", placeholder = "rad1"),
                BlockAttrSpec("cx", "cx", placeholder = "50%"),
                BlockAttrSpec("cy", "cy", placeholder = "50%"),
                BlockAttrSpec("r", "r", placeholder = "50%")
            )
            "stop" -> listOf(
                BlockAttrSpec("offset", "offset", placeholder = "0%"),
                BlockAttrSpec("stop-color", "stop-color", isColor = true, placeholder = "#E0E0E0"),
                BlockAttrSpec("stop-opacity", "opacity", placeholder = "1")
            )
            "use" -> listOf(
                BlockAttrSpec("href", "href", isWide = true, placeholder = "#item"),
                BlockAttrSpec("x", "x", placeholder = "0"),
                BlockAttrSpec("y", "y", placeholder = "0"),
                BlockAttrSpec("transform", "transform", isWide = true, placeholder = "")
            )
            else -> listOf(
                BlockAttrSpec("id", "id", placeholder = "")
            )
        }
    }

    fun summarizeNode(node: SvgLayerNode): String {
        val map = node.attributes.associate { it.name.lowercase() to it.value }
        return when (node.tag.lowercase()) {
            "svg" -> map["viewbox"]?.let { "viewBox $it" } ?: "raíz"
            "rect" -> {
                val x = map["x"] ?: "0"
                val y = map["y"] ?: "0"
                val w = map["width"] ?: "?"
                val h = map["height"] ?: "?"
                "$x,$y · ${w}×${h}"
            }
            "circle" -> "c(${map["cx"] ?: "0"},${map["cy"] ?: "0"}) r=${map["r"] ?: "?"}"
            "ellipse" -> "c(${map["cx"] ?: "0"},${map["cy"] ?: "0"}) ${map["rx"] ?: "?"}×${map["ry"] ?: "?"}"
            "line" -> "(${map["x1"] ?: "0"},${map["y1"] ?: "0"})→(${map["x2"] ?: "0"},${map["y2"] ?: "0"})"
            "path" -> map["d"]?.take(22)?.let { if ((map["d"]?.length ?: 0) > 22) "$it…" else it } ?: ""
            "stop" -> "${map["offset"] ?: "0%"} ${map["stop-color"] ?: ""}".trim()
            "g" -> map["transform"]?.take(22) ?: ""
            else -> map["id"] ?: ""
        }
    }

    // Representa la posición exacta de un atributo dentro de una etiqueta de apertura `<tag ...>`.
    private data class ParsedAttrSpan(
        val name: String,
        val wsBeforeStart: Int,
        val attrStart: Int,
        val attrEnd: Int,
        val valueStart: Int,
        val valueEnd: Int
    )

    private fun parseOpeningTagAttrs(openTag: String): Triple<List<ParsedAttrSpan>, Int, Boolean> {
        val n = openTag.length
        var closeIdx = n - 1
        while (closeIdx > 1 && openTag[closeIdx] != '>') closeIdx--
        val isSelfClosing = closeIdx > 1 && openTag[closeIdx - 1] == '/'
        val bodyEnd = if (isSelfClosing) closeIdx - 1 else closeIdx

        var i = 1
        while (i < bodyEnd && openTag[i].isWhitespace()) i++
        while (i < bodyEnd && !openTag[i].isWhitespace()) i++ // Salta nombre de etiqueta

        val attrs = ArrayList<ParsedAttrSpan>()
        while (i < bodyEnd) {
            val wsStart = i
            while (i < bodyEnd && openTag[i].isWhitespace()) i++
            if (i >= bodyEnd) break

            val attrStart = i
            while (i < bodyEnd && !openTag[i].isWhitespace() && openTag[i] != '=' && openTag[i] != '<') {
                i++
            }
            val attrName = openTag.substring(attrStart, i)
            if (attrName.isEmpty()) {
                i++
                continue
            }

            while (i < bodyEnd && openTag[i].isWhitespace()) i++
            var valStart = i
            var valEnd = i
            if (i < bodyEnd && openTag[i] == '=') {
                i++
                while (i < bodyEnd && openTag[i].isWhitespace()) i++
                if (i < bodyEnd && (openTag[i] == '"' || openTag[i] == '\'')) {
                    val q = openTag[i++]
                    valStart = i
                    while (i < bodyEnd && openTag[i] != q) i++
                    valEnd = i
                    if (i < bodyEnd) i++
                }
            }
            attrs.add(ParsedAttrSpan(attrName, wsStart, attrStart, i, valStart, valEnd))
        }

        // Posición justo antes del cierre `/>` o `>` (conservando espacios previos si los hay).
        var insertBeforeClose = bodyEnd
        while (insertBeforeClose > 1 && openTag[insertBeforeClose - 1] == ' ') {
            insertBeforeClose--
        }
        return Triple(attrs, insertBeforeClose, isSelfClosing)
    }

    private fun lineIndentAt(source: String, offset: Int): String {
        val clamped = offset.coerceIn(0, source.length)
        val lineStart = source.lastIndexOf('\n', (clamped - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
        var p = lineStart
        while (p < source.length && (source[p] == ' ' || source[p] == '\t')) p++
        return source.substring(lineStart, p)
    }

    private fun escapeAttrValue(value: String): String {
        return xmlEntityRegex.replace(value, "&amp;")
            .replace("<", "&lt;")
            .replace("\"", "&quot;")
    }

    // Mutación quirúrgica de un atributo dentro de la etiqueta de apertura del bloque.
    // Solo toca la subcadena `[node.startOffset, node.openTagEndOffset]` para preservar
    // comentarios (<!-- #region -->), hijos, indentación y atributos no editados.
    fun setBlockAttribute(
        xml: String,
        node: SvgLayerNode,
        attrName: String,
        newValue: String,
        removeIfEmpty: Boolean = true
    ): String {
        val cleanName = attrName.trim()
        if (cleanName.isEmpty()) return xml
        if (node.startOffset < 0 || node.openTagEndOffset > xml.length || node.startOffset >= node.openTagEndOffset) {
            return xml
        }

        val openTag = xml.substring(node.startOffset, node.openTagEndOffset)
        val (attrs, insertBeforeClose, _) = parseOpeningTagAttrs(openTag)
        val existing = attrs.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }

        val updatedOpenTag = if (existing != null) {
            if (removeIfEmpty && newValue.isEmpty()) {
                val between = openTag.substring(existing.wsBeforeStart, existing.attrStart)
                val cutStart = if (between.contains('\n')) {
                    existing.wsBeforeStart + between.lastIndexOf('\n')
                } else {
                    existing.wsBeforeStart
                }
                openTag.substring(0, cutStart) + openTag.substring(existing.attrEnd)
            } else {
                openTag.substring(0, existing.valueStart) +
                    escapeAttrValue(newValue) +
                    openTag.substring(existing.valueEnd)
            }
        } else {
            if (removeIfEmpty && newValue.isEmpty()) return xml
            val escaped = escapeAttrValue(newValue)
            val isMultiline = openTag.contains('\n')
            if (isMultiline) {
                val tagIndent = lineIndentAt(xml, node.startOffset)
                val attrIndent = attrs.lastOrNull()?.let { span ->
                    val seg = openTag.substring(span.wsBeforeStart, span.attrStart)
                    val nl = seg.lastIndexOf('\n')
                    if (nl >= 0) seg.substring(nl + 1) else tagIndent
                } ?: tagIndent
                val closePos = run {
                    var c = openTag.length - 1
                    while (c > 1 && openTag[c] != '>') c--
                    if (c > 1 && openTag[c - 1] == '/') c - 1 else c
                }
                val lineStartBeforeClose = openTag.lastIndexOf('\n', (closePos - 1).coerceAtLeast(0))
                val insertionPoint = if (lineStartBeforeClose >= 0) lineStartBeforeClose else closePos
                openTag.substring(0, insertionPoint) +
                    "\n$attrIndent$cleanName=\"$escaped\"" +
                    openTag.substring(insertionPoint)
            } else {
                openTag.substring(0, insertBeforeClose) +
                    " $cleanName=\"$escaped\"" +
                    openTag.substring(insertBeforeClose)
            }
        }

        return xml.substring(0, node.startOffset) + updatedOpenTag + xml.substring(node.openTagEndOffset)
    }

    fun removeBlockAttribute(xml: String, node: SvgLayerNode, attrName: String): String {
        return setBlockAttribute(xml, node, attrName, "", removeIfEmpty = true)
    }

    private val xmlEntityRegex = Regex("&(?!([a-zA-Z]+|#\\d+|#x[0-9a-fA-F]+);)")

    private fun escapeXmlText(text: String): String {
        return xmlEntityRegex.replace(text, "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }

    // Actualiza el contenido textual de nodos hoja como `<text>` o `<title>`.
    fun setBlockTextContent(xml: String, node: SvgLayerNode, newText: String): String {
        if (node.selfClosing ||
            node.openTagEndOffset < 0 ||
            node.closeTagStartOffset < node.openTagEndOffset ||
            node.closeTagStartOffset > xml.length
        ) {
            return xml
        }
        return xml.substring(0, node.openTagEndOffset) +
            escapeXmlText(newText) +
            xml.substring(node.closeTagStartOffset)
    }

    fun buildDefaultBlockSnippet(
        tag: String,
        indent: String,
        indentUnit: String = "  ",
        multilineAttrs: Boolean = true
    ): String {
        fun fmtAttrs(attrs: List<Pair<String, String>>, selfClosing: Boolean = true): String {
            return if (multilineAttrs) {
                buildString {
                    append(indent).append('<').append(tag)
                    for ((k, v) in attrs) {
                        append('\n').append(indent).append(k).append("=\"").append(v).append('"')
                    }
                    append('\n').append(indent).append(if (selfClosing) "/>" else ">")
                }
            } else {
                val joined = attrs.joinToString(" ") { (k, v) -> "$k=\"$v\"" }
                if (selfClosing) {
                    "$indent<$tag $joined />"
                } else {
                    "$indent<$tag $joined>"
                }
            }
        }

        return when (tag.lowercase()) {
            "rect" -> fmtAttrs(
                listOf(
                    "x" to "0", "y" to "0", "width" to "16", "height" to "16",
                    "fill" to "#E0E0E0"
                )
            )
            "circle" -> fmtAttrs(
                listOf("cx" to "16", "cy" to "16", "r" to "8", "fill" to "#E0E0E0")
            )
            "ellipse" -> fmtAttrs(
                listOf("cx" to "16", "cy" to "16", "rx" to "10", "ry" to "6", "fill" to "#E0E0E0")
            )
            "line" -> fmtAttrs(
                listOf(
                    "x1" to "4", "y1" to "4", "x2" to "28", "y2" to "28",
                    "stroke" to "#E0E0E0", "stroke-width" to "2"
                )
            )
            "polygon" -> fmtAttrs(
                listOf("points" to "16,4 28,28 4,28", "fill" to "#E0E0E0")
            )
            "polyline" -> fmtAttrs(
                listOf("points" to "4,24 16,8 28,24", "fill" to "none", "stroke" to "#E0E0E0", "stroke-width" to "2")
            )
            "path" -> fmtAttrs(
                listOf("d" to "M 4 16 L 28 16", "fill" to "none", "stroke" to "#E0E0E0", "stroke-width" to "2")
            )
            "g" -> {
                val childIndent = indent + indentUnit
                val childRect = buildDefaultBlockSnippet("rect", childIndent, indentUnit, multilineAttrs)
                "$indent<g>\n$childRect\n$indent</g>"
            }
            "defs" -> "$indent<defs>\n$indent</defs>"
            "clippath" -> "$indent<clipPath id=\"clip1\">\n$indent</clipPath>"
            "lineargradient" -> "$indent<linearGradient id=\"grad1\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"0%\">\n$indent$indentUnit<stop offset=\"0%\" stop-color=\"#E0E0E0\" />\n$indent$indentUnit<stop offset=\"100%\" stop-color=\"#666666\" />\n$indent</linearGradient>"
            "stop" -> fmtAttrs(listOf("offset" to "50%", "stop-color" to "#E0E0E0"))
            "text" -> "$indent<text x=\"4\" y=\"16\" font-size=\"10\" fill=\"#E0E0E0\">Texto</text>"
            "use" -> fmtAttrs(listOf("href" to "#item", "x" to "0", "y" to "0"))
            else -> "$indent<$tag />"
        }
    }

    // Inserta un nodo hijo al final de un bloque contenedor. Si estaba autocerrado (`<g />`),
    // lo expande automáticamente a `<g>...</g>` antes de insertar al hijo.
    fun insertChildBlock(
        xml: String,
        parentNode: SvgLayerNode,
        childTag: String,
        preferMultilineAttrs: Boolean,
        indentWidth: Int = 2
    ): String {
        val indentUnit = " ".repeat(if (indentWidth == 4) 4 else 2)
        val parentIndent = lineIndentAt(xml, parentNode.startOffset)
        val childIndent = parentIndent + indentUnit
        val snippet = buildDefaultBlockSnippet(childTag, childIndent, indentUnit, preferMultilineAttrs)

        if (parentNode.selfClosing) {
            if (parentNode.startOffset < 0 || parentNode.openTagEndOffset > xml.length) return xml
            val openTag = xml.substring(parentNode.startOffset, parentNode.openTagEndOffset)
            val slashPos = openTag.lastIndexOf("/>")
            if (slashPos < 0) return xml
            var cutBeforeSlash = slashPos
            while (cutBeforeSlash > 1 && openTag[cutBeforeSlash - 1] == ' ') cutBeforeSlash--
            val expanded = openTag.substring(0, cutBeforeSlash) +
                ">\n$snippet\n$parentIndent</${parentNode.tag}>"
            return xml.substring(0, parentNode.startOffset) +
                expanded +
                xml.substring(parentNode.openTagEndOffset)
        }

        if (parentNode.closeTagStartOffset < 0 || parentNode.closeTagStartOffset > xml.length) {
            return xml
        }
        val closeLineStart = xml.lastIndexOf('\n', (parentNode.closeTagStartOffset - 1).coerceAtLeast(0))
            .let { if (it == -1) 0 else it + 1 }

        return if (closeLineStart > parentNode.openTagEndOffset) {
            xml.substring(0, closeLineStart) +
                snippet + "\n" +
                xml.substring(closeLineStart)
        } else {
            xml.substring(0, parentNode.closeTagStartOffset) +
                "\n$snippet\n$parentIndent" +
                xml.substring(parentNode.closeTagStartOffset)
        }
    }

    fun duplicateBlock(xml: String, node: SvgLayerNode): String {
        if (node.parentIndex < 0) return xml
        if (node.startOffset < 0 || node.endOffset > xml.length || node.startOffset >= node.endOffset) {
            return xml
        }
        val slice = xml.substring(node.startOffset, node.endOffset)
        val indent = lineIndentAt(xml, node.startOffset)
        return xml.substring(0, node.endOffset) + "\n$indent$slice" + xml.substring(node.endOffset)
    }

    fun deleteBlock(xml: String, node: SvgLayerNode): String {
        if (node.parentIndex < 0) return xml
        if (node.startOffset < 0 || node.endOffset > xml.length || node.startOffset >= node.endOffset) {
            return xml
        }

        val lineStart = xml.lastIndexOf('\n', (node.startOffset - 1).coerceAtLeast(0))
            .let { if (it == -1) 0 else it + 1 }
        val onlyIndentBefore = xml.substring(lineStart, node.startOffset).all { it == ' ' || it == '\t' }

        var afterEnd = node.endOffset
        while (afterEnd < xml.length && (xml[afterEnd] == ' ' || xml[afterEnd] == '\t')) afterEnd++
        val onlySpaceAfter = afterEnd >= xml.length || xml[afterEnd] == '\n'

        return if (onlyIndentBefore && onlySpaceAfter) {
            val cutEnd = if (afterEnd < xml.length && xml[afterEnd] == '\n') afterEnd + 1 else afterEnd
            val cutStart = if (cutEnd == xml.length && lineStart > 0 && xml[lineStart - 1] == '\n') {
                lineStart - 1
            } else {
                lineStart
            }
            xml.substring(0, cutStart) + xml.substring(cutEnd)
        } else {
            xml.substring(0, node.startOffset) + xml.substring(node.endOffset)
        }
    }

    // Reordena el bloque intercambiándolo con su hermano anterior (-1) o siguiente (+1).
    fun moveBlockAmongSiblings(
        xml: String,
        node: SvgLayerNode,
        allNodes: List<SvgLayerNode>,
        direction: Int
    ): String {
        if (node.parentIndex < 0 || direction == 0) return xml
        val siblings = allNodes.filter { it.parentIndex == node.parentIndex }
        val pos = siblings.indexOfFirst { it.index == node.index }
        val targetPos = pos + if (direction < 0) -1 else 1
        if (pos < 0 || targetPos !in siblings.indices) return xml

        val a = siblings[pos]
        val b = siblings[targetPos]
        val first = if (a.startOffset <= b.startOffset) a else b
        val second = if (a.startOffset <= b.startOffset) b else a

        if (first.startOffset < 0 ||
            first.endOffset > second.startOffset ||
            second.endOffset > xml.length
        ) {
            return xml
        }

        val firstSlice = xml.substring(first.startOffset, first.endOffset)
        val middleSlice = xml.substring(first.endOffset, second.startOffset)
        val secondSlice = xml.substring(second.startOffset, second.endOffset)

        return xml.substring(0, first.startOffset) +
            secondSlice +
            middleSlice +
            firstSlice +
            xml.substring(second.endOffset)
    }
}
