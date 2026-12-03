package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

// Resaltado sintáctico desaturado que conserva exactamente la longitud e índices del texto
// (OffsetMapping.Identity), evitando cualquier IllegalStateException en Jetpack Compose.
object SvgSyntaxHighlighter {
    private val ColorPunctuation = Color(0xFF707880)
    private val ColorTagName = Color(0xFF8AB4F8)     // Azul pizarra suave
    private val ColorAttrName = Color(0xFFB0BEC5)    // Gris azulado
    private val ColorAttrValue = Color(0xFFA3BE8C)   // Verde salvia
    private val ColorNumber = Color(0xFFD8B48A)      // Arena suave
    private val ColorComment = Color(0xFF666666)
    private val ColorRegion = Color(0xFF90A4AE)      // Directivas #region / #endregion
    private val ColorText = Color(0xFFE0E0E0)

    private val commentRegex = Regex("""<!--([\s\S]*?)-->""")
    private val tagRegex = Regex("""</?([A-Za-z_][\w:.-]*)([^>]*?)/?>""")
    private val attrRegex = Regex("""([A-Za-z_][\w:.-]*)\s*=\s*("[^"]*"|'[^']*')""")
    private val numberRegex = Regex("""(?<![A-Za-z_#])-?\d+(?:\.\d+)?""")

    fun highlight(source: String): AnnotatedString {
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

        tagRegex.findAll(source).forEach { tagMatch ->
            val tagStart = tagMatch.range.first
            val tagEnd = tagMatch.range.last + 1
            val rawTag = tagMatch.value

            val openLen = if (rawTag.startsWith("</")) 2 else 1
            safeStyle(SpanStyle(color = ColorPunctuation), tagStart, tagStart + openLen)

            val closeLen = if (rawTag.endsWith("/>")) 2 else 1
            safeStyle(SpanStyle(color = ColorPunctuation), tagEnd - closeLen, tagEnd)

            val nameGroup = tagMatch.groups[1]
            if (nameGroup != null) {
                safeStyle(
                    SpanStyle(color = ColorTagName, fontWeight = FontWeight.SemiBold),
                    nameGroup.range.first,
                    nameGroup.range.last + 1
                )
            }

            val attrsGroup = tagMatch.groups[2]
            if (attrsGroup != null && attrsGroup.value.isNotEmpty()) {
                val baseOffset = attrsGroup.range.first
                attrRegex.findAll(attrsGroup.value).forEach { attrMatch ->
                    val nameG = attrMatch.groups[1]
                    val valG = attrMatch.groups[2]
                    if (nameG != null) {
                        safeStyle(
                            SpanStyle(color = ColorAttrName),
                            baseOffset + nameG.range.first,
                            baseOffset + nameG.range.last + 1
                        )
                    }
                    if (valG != null) {
                        val valStart = baseOffset + valG.range.first
                        val valEnd = baseOffset + valG.range.last + 1
                        val eqPos = source.indexOf('=', baseOffset + (nameG?.range?.last ?: 0))
                        if (eqPos in tagStart until valStart) {
                            safeStyle(SpanStyle(color = ColorPunctuation), eqPos, eqPos + 1)
                        }
                        safeStyle(SpanStyle(color = ColorAttrValue), valStart, valEnd)

                        if (valEnd - valStart > 2 && valStart + 1 < valEnd - 1) {
                            val inner = source.substring(valStart + 1, valEnd - 1)
                            numberRegex.findAll(inner).forEach { numMatch ->
                                safeStyle(
                                    SpanStyle(color = ColorNumber),
                                    valStart + 1 + numMatch.range.first,
                                    valStart + 1 + numMatch.range.last + 1
                                )
                            }
                        }
                    }
                }
            }
        }

        commentRegex.findAll(source).forEach { commentMatch ->
            val body = commentMatch.groups[1]?.value?.trim()?.lowercase().orEmpty()
            val isRegion = body.startsWith("#region") || body.startsWith("#endregion")
            safeStyle(
                SpanStyle(
                    color = if (isRegion) ColorRegion else ColorComment,
                    fontStyle = if (isRegion) FontStyle.Normal else FontStyle.Italic,
                    fontWeight = if (isRegion) FontWeight.Medium else FontWeight.Normal
                ),
                commentMatch.range.first,
                commentMatch.range.last + 1
            )
        }

        return builder.toAnnotatedString()
    }
}

class SvgSyntaxHighlightVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        // Contrato estricto 1:1: mismo texto base y OffsetMapping.Identity.
        return TransformedText(SvgSyntaxHighlighter.highlight(text.text), OffsetMapping.Identity)
    }
}
