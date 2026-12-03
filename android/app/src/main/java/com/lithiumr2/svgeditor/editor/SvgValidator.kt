package com.lithiumr2.svgeditor.editor

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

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
        val viewBox: ViewBoxBounds
    ) : SvgValidationResult

    data class Invalid(
        val line: Int,
        val message: String
    ) : SvgValidationResult
}

object SvgValidator {

    fun validate(raw: String): SvgValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return SvgValidationResult.Invalid(line = 1, message = "Empty SVG document")
        }

        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = true
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(trimmed))

            var rootChecked = false
            var viewBox = ViewBoxBounds()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && !rootChecked) {
                    rootChecked = true
                    if (!parser.name.equals("svg", ignoreCase = true)) {
                        return SvgValidationResult.Invalid(
                            line = parser.lineNumber.coerceAtLeast(1),
                            message = "Root element must be <svg>"
                        )
                    }
                    val vbAttr = parser.getAttributeValue(null, "viewBox")
                    val wAttr = parser.getAttributeValue(null, "width")
                    val hAttr = parser.getAttributeValue(null, "height")
                    viewBox = parseViewBox(vbAttr, wAttr, hAttr)
                }
                event = parser.next()
            }

            if (!rootChecked) {
                SvgValidationResult.Invalid(line = 1, message = "Missing <svg> root")
            } else {
                SvgValidationResult.Valid(svgCode = trimmed, viewBox = viewBox)
            }
        } catch (e: XmlPullParserException) {
            val line = e.lineNumber.takeIf { it > 0 } ?: 1
            val rawMsg = e.message?.substringBefore(" (position:")?.trim()
                ?: "Incomplete XML syntax"
            SvgValidationResult.Invalid(line = line, message = rawMsg)
        } catch (e: Exception) {
            SvgValidationResult.Invalid(
                line = 1,
                message = e.message ?: "Invalid SVG markup"
            )
        }
    }

    private fun parseViewBox(
        viewBoxAttr: String?,
        widthAttr: String?,
        heightAttr: String?
    ): ViewBoxBounds {
        if (!viewBoxAttr.isNullOrBlank()) {
            val parts = viewBoxAttr.trim()
                .split(Regex("[\\s,]+"))
                .mapNotNull { it.toFloatOrNull() }
            if (parts.size == 4 && parts[2] > 0f && parts[3] > 0f) {
                return ViewBoxBounds(parts[0], parts[1], parts[2], parts[3])
            }
        }
        val w = widthAttr?.replace(Regex("[^0-9.]"), "")?.toFloatOrNull()
        val h = heightAttr?.replace(Regex("[^0-9.]"), "")?.toFloatOrNull()
        if (w != null && h != null && w > 0f && h > 0f) {
            return ViewBoxBounds(0f, 0f, w, h)
        }
        return ViewBoxBounds(0f, 0f, 32f, 32f)
    }
}
