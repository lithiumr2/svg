package com.lithiumr2.svgeditor.editor

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Representa un literal hexadecimal (#RGB, #RRGGBB o #RRGGBBAA) encontrado en el código SVG.
data class HexColorSpan(
    val raw: String,
    val normalizedRgbaHex: String,
    val startOffset: Int,
    val endOffset: Int,
    val line: Int,
    val hasExplicitAlpha: Boolean
)

// Utilidades de parseo y conversión hexadecimal/HSV compartidas entre el editor,
// el selector de color sobrio y el respaldo en Kotlin puro cuando el motor C++ está desactivado.
object SvgColorUtils {

    private fun isHexDigit(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    private fun isIdentChar(c: Char): Boolean =
        isHexDigit(c) || c in 'g'..'z' || c in 'G'..'Z' || c == '_' || c == '-'

    // Escaneo lineal O(n) en Kotlin (equivalente al escáner C++) ignorando comentarios XML.
    fun scanHexColors(source: String): List<HexColorSpan> {
        if (source.isEmpty()) return emptyList()
        val out = ArrayList<HexColorSpan>()
        val n = source.length
        var line = 1
        var i = 0

        while (i < n) {
            val ch = source[i]
            if (ch == '\n') {
                line++
                i++
                continue
            }
            if (ch == '<' && i + 3 < n && source.startsWith("<!--", i)) {
                val close = source.indexOf("-->", i + 4)
                val target = if (close == -1) n else close + 3
                while (i < target) {
                    if (source[i] == '\n') line++
                    i++
                }
                continue
            }
            if (ch == '#') {
                val prevOk = i == 0 || (!source[i - 1].isLetterOrDigit() && source[i - 1] != '_')
                val urlPrefix = i >= 4 && source.substring(i - 4, i).equals("url(", ignoreCase = true)
                if (prevOk && !urlPrefix) {
                    var j = i + 1
                    while (j < n && isHexDigit(source[j]) && j - (i + 1) < 9) {
                        j++
                    }
                    val digitLen = j - (i + 1)
                    val nextOk = j >= n || !isIdentChar(source[j])
                    if (nextOk && (digitLen == 3 || digitLen == 6 || digitLen == 8)) {
                        val raw = source.substring(i, j)
                        val normalized = normalizeToRgbaHex(raw)
                        if (normalized != null) {
                            out.add(
                                HexColorSpan(
                                    raw = raw,
                                    normalizedRgbaHex = normalized,
                                    startOffset = i,
                                    endOffset = j,
                                    line = line,
                                    hasExplicitAlpha = digitLen == 8
                                )
                            )
                        }
                    }
                }
            }
            i++
        }
        return out
    }

    // Normaliza #RGB, #RRGGBB o #RRGGBBAA al formato canónico #RRGGBBAA en mayúsculas.
    fun normalizeToRgbaHex(raw: String): String? {
        val hex = raw.trim().removePrefix("#")
        return when (hex.length) {
            3 -> {
                if (!hex.all(::isHexDigit)) return null
                val r = "${hex[0]}${hex[0]}"
                val g = "${hex[1]}${hex[1]}"
                val b = "${hex[2]}${hex[2]}"
                "#${(r + g + b).uppercase()}FF"
            }
            6 -> {
                if (!hex.all(::isHexDigit)) return null
                "#${hex.uppercase()}FF"
            }
            8 -> {
                if (!hex.all(::isHexDigit)) return null
                "#${hex.uppercase()}"
            }
            else -> null
        }
    }

    // Convierte un #RRGGBBAA o #RRGGBB a Color de Jetpack Compose (formato interno ARGB).
    fun parseComposeColor(hex: String): Color? {
        val norm = normalizeToRgbaHex(hex) ?: return null
        val r = norm.substring(1, 3).toInt(16)
        val g = norm.substring(3, 5).toInt(16)
        val b = norm.substring(5, 7).toInt(16)
        val a = norm.substring(7, 9).toInt(16)
        return Color(red = r, green = g, blue = b, alpha = a)
    }

    fun formatHex(r: Int, g: Int, b: Int, a: Int, includeAlpha: Boolean): String {
        val rr = r.coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
        val gg = g.coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
        val bb = b.coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
        return if (includeAlpha) {
            val aa = a.coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
            "#$rr$gg$bb$aa"
        } else {
            "#$rr$gg$bb"
        }
    }

    data class HsvaColor(
        val hue: Float,        // 0..360
        val saturation: Float, // 0..1
        val value: Float,      // 0..1
        val alpha: Float       // 0..1
    )

    fun hexToHsva(hex: String): HsvaColor {
        val norm = normalizeToRgbaHex(hex) ?: "#E0E0E0FF"
        val r = norm.substring(1, 3).toInt(16) / 255f
        val g = norm.substring(3, 5).toInt(16) / 255f
        val b = norm.substring(5, 7).toInt(16) / 255f
        val a = norm.substring(7, 9).toInt(16) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val hue = when {
            delta < 1e-5f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val sat = if (maxC < 1e-5f) 0f else delta / maxC
        return HsvaColor(hue = hue, saturation = sat, value = maxC, alpha = a)
    }

    fun hsvaToHex(hsva: HsvaColor, includeAlpha: Boolean): String {
        val h = ((hsva.hue % 360f) + 360f) % 360f
        val s = hsva.saturation.coerceIn(0f, 1f)
        val v = hsva.value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c

        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        val a = (hsva.alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return formatHex(r, g, b, a, includeAlpha)
    }

    // Formatea un código hex canónico preservando o descartando alfa según la preferencia del selector.
    fun toCompactDisplayHex(rawOrNorm: String): String {
        val norm = normalizeToRgbaHex(rawOrNorm) ?: return rawOrNorm
        return if (norm.endsWith("FF")) norm.substring(0, 7) else norm
    }
}
