package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

// Resaltado sintáctico desaturado en un solo recorrido lineal O(n) que conserva exactamente
// la longitud e índices del texto (OffsetMapping.Identity), evitando cualquier IllegalStateException.
object SvgSyntaxHighlighter {
    private val ColorPunctuation = Color(0xFF7A7A7A) // Cierres />, </svg> y operador =
    private val ColorTagName = Color(0xFF9BB8E8)     // Etiquetas (<svg>, <g>, <circle>, ...)
    private val ColorAttrName = Color(0xFFB8C4D0)    // Nombres de atributos (viewBox, cx, fill, ...)
    private val ColorAttrValue = Color(0xFFA8C59E)   // Valores entre comillas ("0", "#E04852", ...)
    private val ColorComment = Color(0xFF5C5C5C)     // Comentarios XML
    private val ColorRegion = Color(0xFF90A4AE)      // Directivas #region / #endregion
    private val ColorText = Color(0xFFE0E0E0)
    private val ColorTagMatchBg = Color(0xFF2B2B2B)
    private val ColorSearchBg = Color(0xFF2D2D2D)
    private val ColorSearchActiveBg = Color(0xFF4A4A4A)

    private fun isIdentStart(c: Char): Boolean =
        c in 'A'..'Z' || c in 'a'..'z' || c == '_'

    private fun isIdentPart(c: Char): Boolean =
        isIdentStart(c) || c in '0'..'9' || c == ':' || c == '.' || c == '-'

    fun highlight(
        source: String,
        matchingTagRanges: List<TextRange> = emptyList(),
        searchMatches: List<TextRange> = emptyList(),
        activeSearchIndex: Int = -1
    ): AnnotatedString {
        if (source.isEmpty()) return AnnotatedString("")

        val len = source.length
        val builder = AnnotatedString.Builder(source)

        fun safeStyle(style: SpanStyle, start: Int, end: Int) {
            val s = start.coerceIn(0, len)
            val e = end.coerceIn(0, len)
            if (s < e) {
                builder.addStyle(style, s, e)
            }
        }

        safeStyle(SpanStyle(color = ColorText), 0, len)

        var i = 0
        while (i < len) {
            if (source[i] != '<') {
                i++
                continue
            }

            // Comentario <!-- ... --> (incluyendo directivas #region / #endregion)
            if (i + 3 < len && source.startsWith("<!--", i)) {
                val closeIdx = source.indexOf("-->", i + 4)
                val end = if (closeIdx == -1) len else closeIdx + 3
                val inner = source.substring(i + 4, if (closeIdx == -1) len else closeIdx).trim().lowercase()
                val isRegion = inner.startsWith("#region") || inner.startsWith("#endregion")
                safeStyle(
                    SpanStyle(
                        color = if (isRegion) ColorRegion else ColorComment,
                        fontStyle = if (isRegion) FontStyle.Normal else FontStyle.Italic,
                        fontWeight = if (isRegion) FontWeight.Medium else FontWeight.Normal
                    ),
                    i,
                    end
                )
                i = end
                continue
            }

            // Instrucción <?xml ... ?>
            if (i + 1 < len && source[i + 1] == '?') {
                val closeIdx = source.indexOf("?>", i + 2)
                val end = if (closeIdx == -1) len else closeIdx + 2
                safeStyle(SpanStyle(color = ColorComment), i, end)
                i = end
                continue
            }

            // Apertura '<' o '</'
            val isClosing = i + 1 < len && source[i + 1] == '/'
            val bracketEnd = if (isClosing) i + 2 else i + 1
            safeStyle(SpanStyle(color = ColorPunctuation), i, bracketEnd)
            i = bracketEnd

            // Nombre de etiqueta
            if (i < len && isIdentStart(source[i])) {
                val nameStart = i
                i++
                while (i < len && isIdentPart(source[i])) i++
                safeStyle(SpanStyle(color = ColorTagName, fontWeight = FontWeight.SemiBold), nameStart, i)
            }

            // Atributos y cierre dentro de la etiqueta (soporta múltiples líneas)
            while (i < len) {
                val ch = source[i]
                if (ch.isWhitespace()) {
                    i++
                    continue
                }
                if (ch == '/' && i + 1 < len && source[i + 1] == '>') {
                    safeStyle(SpanStyle(color = ColorPunctuation), i, i + 2)
                    i += 2
                    break
                }
                if (ch == '>') {
                    safeStyle(SpanStyle(color = ColorPunctuation), i, i + 1)
                    i++
                    break
                }
                if (ch == '<') {
                    break
                }
                if (ch == '=') {
                    safeStyle(SpanStyle(color = ColorPunctuation), i, i + 1)
                    i++
                    continue
                }
                if (ch == '"' || ch == '\'') {
                    val closeQuote = source.indexOf(ch, i + 1)
                    val valEnd = if (closeQuote == -1) len else closeQuote + 1
                    safeStyle(SpanStyle(color = ColorAttrValue), i, valEnd)
                    i = valEnd
                    continue
                }
                if (isIdentStart(ch)) {
                    val attrStart = i
                    i++
                    while (i < len && isIdentPart(source[i])) i++
                    safeStyle(SpanStyle(color = ColorAttrName), attrStart, i)
                    continue
                }
                i++
            }
        }

        // Resaltado sutil de par de etiquetas apertura/cierre (<g> ↔ </g>)
        for (range in matchingTagRanges) {
            safeStyle(
                SpanStyle(
                    background = ColorTagMatchBg,
                    color = Color(0xFFFFFFFF),
                    fontWeight = FontWeight.SemiBold
                ),
                range.min,
                range.max
            )
        }

        // Resaltado de coincidencias de Buscar y Reemplazar
        searchMatches.forEachIndexed { idx, range ->
            val isActive = idx == activeSearchIndex
            safeStyle(
                SpanStyle(
                    background = if (isActive) ColorSearchActiveBg else ColorSearchBg,
                    color = Color(0xFFFFFFFF),
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                ),
                range.min,
                range.max
            )
        }

        return builder.toAnnotatedString()
    }
}

class SvgSyntaxHighlightVisualTransformation(
    private val matchingTagRanges: List<TextRange> = emptyList(),
    private val searchMatches: List<TextRange> = emptyList(),
    private val activeSearchIndex: Int = -1
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        // Contrato estricto 1:1: mismo texto base y OffsetMapping.Identity.
        return TransformedText(
            SvgSyntaxHighlighter.highlight(
                source = text.text,
                matchingTagRanges = matchingTagRanges,
                searchMatches = searchMatches,
                activeSearchIndex = activeSearchIndex
            ),
            OffsetMapping.Identity
        )
    }
}
