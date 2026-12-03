package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

object SvgSyntaxHighlighter {
    // Paleta sintáctica sobria y desaturada sobre carcasa en escala de grises.
    private val ColorPunctuation = Color(0xFF6E7681)
    private val ColorTagName = Color(0xFF8AB4F8)     // Azul pizarra suave
    private val ColorAttrName = Color(0xFFB0BEC5)    // Gris azulado
    private val ColorAttrValue = Color(0xFFA3BE8C)   // Verde salvia
    private val ColorNumber = Color(0xFFD8B48A)      // Arena suave para coordenadas/números
    private val ColorComment = Color(0xFF666666)
    private val ColorText = Color(0xFFE0E0E0)

    private val commentRegex = Regex("""<!--([\s\S]*?)-->""")
    private val tagRegex = Regex("""</?([A-Za-z_][\w:.-]*)([^>]*?)/?>""")
    private val attrRegex = Regex("""([A-Za-z_][\w:.-]*)\s*=\s*("[^"]*"|'[^']*')""")
    private val numberRegex = Regex("""(?<![A-Za-z_#])-?\d+(?:\.\d+)?""")

    fun highlight(source: String): AnnotatedString {
        val builder = AnnotatedString.Builder(source)
        builder.addStyle(SpanStyle(color = ColorText), 0, source.length)

        tagRegex.findAll(source).forEach { tagMatch ->
            val tagStart = tagMatch.range.first
            val tagEnd = tagMatch.range.last + 1
            val rawTag = tagMatch.value

            val openLen = if (rawTag.startsWith("</")) 2 else 1
            builder.addStyle(
                SpanStyle(color = ColorPunctuation),
                tagStart,
                (tagStart + openLen).coerceAtMost(tagEnd)
            )

            val closeLen = if (rawTag.endsWith("/>")) 2 else 1
            builder.addStyle(
                SpanStyle(color = ColorPunctuation),
                (tagEnd - closeLen).coerceAtLeast(tagStart),
                tagEnd
            )

            val nameGroup = tagMatch.groups[1]
            if (nameGroup != null) {
                builder.addStyle(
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
                        builder.addStyle(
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
                            builder.addStyle(SpanStyle(color = ColorPunctuation), eqPos, eqPos + 1)
                        }
                        builder.addStyle(SpanStyle(color = ColorAttrValue), valStart, valEnd)

                        // Resalta coordenadas y medidas numéricas dentro de los atributos
                        if (valEnd - valStart > 2) {
                            val inner = source.substring(valStart + 1, valEnd - 1)
                            numberRegex.findAll(inner).forEach { numMatch ->
                                builder.addStyle(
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
            builder.addStyle(
                SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic),
                commentMatch.range.first,
                commentMatch.range.last + 1
            )
        }

        return builder.toAnnotatedString()
    }
}

// VisualTransformation conserva exactamente los índices 1:1 (OffsetMapping.Identity)
// para no desfasar el cursor ni los menús contextuales de copiar/pegar.
class SvgSyntaxVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(
            text = SvgSyntaxHighlighter.highlight(text.text),
            offsetMapping = OffsetMapping.Identity
        )
    }
}
