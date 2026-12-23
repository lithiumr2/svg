package com.lithiumr2.svgeditor.editor

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

// Representa una paleta de colores cargada desde la carpeta del proyecto o importada manualmente.
data class ColorPalette(
    val id: String,
    val name: String,
    val formatLabel: String,
    val source: String, // "workspace" | "imported"
    val colors: List<String>,
    val relativePath: String? = null
)

// Analizador y exportador multi-formato de paletas de color:
// Soporta .pallete, .palette, .gpl (GIMP/Inkscape/Aseprite), .pal (JASC-PAL y RIFF PAL binario),
// .hex (Lospec), .txt (Paint.NET AARRGGBB y listas hex), .tres (Godot ColorPalette/PackedColorArray),
// .json, .css, .aco (Adobe Color Swatch binario) y .ase (Adobe Swatch Exchange binario).
object SvgPaletteParser {

    val SUPPORTED_EXTENSIONS = setOf(
        "pallete", "palette", "gpl", "pal", "hex", "txt", "tres", "json", "css", "aco", "ase"
    )

    fun isSupportedPaletteFileName(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in SUPPORTED_EXTENSIONS
    }

    fun detectFormatLabel(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return if (ext.isNotEmpty()) ext.uppercase() else "PAL"
    }

    fun parseBytes(
        id: String,
        fileName: String,
        bytes: ByteArray,
        source: String,
        relativePath: String? = null
    ): ColorPalette? {
        if (bytes.isEmpty()) return null
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val displayTitleFromFile = fileName.substringBeforeLast('.').ifBlank { fileName }

        // 1. Detección binaria por firma o extensión (.aco, .ase, RIFF .pal)
        if (ext == "aco") {
            val acoColors = parseAcoBinary(bytes)
            if (acoColors.isNotEmpty()) {
                return ColorPalette(
                    id = id,
                    name = displayTitleFromFile,
                    formatLabel = "ACO",
                    source = source,
                    colors = acoColors,
                    relativePath = relativePath
                )
            }
        }
        if (ext == "ase" || startsWithAscii(bytes, "ASEF")) {
            val aseColors = parseAseBinary(bytes)
            if (aseColors.isNotEmpty()) {
                return ColorPalette(
                    id = id,
                    name = displayTitleFromFile,
                    formatLabel = "ASE",
                    source = source,
                    colors = aseColors,
                    relativePath = relativePath
                )
            }
        }
        if (startsWithAscii(bytes, "RIFF") && bytes.size >= 12 &&
            bytes[8] == 'P'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'L'.code.toByte() &&
            bytes[11] == ' '.code.toByte()
        ) {
            val riffColors = parseRiffPalBinary(bytes)
            if (riffColors.isNotEmpty()) {
                return ColorPalette(
                    id = id,
                    name = displayTitleFromFile,
                    formatLabel = "PAL",
                    source = source,
                    colors = riffColors,
                    relativePath = relativePath
                )
            }
        }

        val text = decodeUtf8StrippingBom(bytes)
        val parsed = parseText(fileName, text) ?: return null
        return ColorPalette(
            id = id,
            name = parsed.first ?: displayTitleFromFile,
            formatLabel = detectFormatLabel(fileName),
            source = source,
            colors = parsed.second,
            relativePath = relativePath
        )
    }

    fun parseText(fileName: String, rawText: String): Pair<String?, List<String>>? {
        val text = rawText.removePrefix("\uFEFF")
        if (text.isBlank()) return null
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val trimmed = text.trimStart()

        // 1. GIMP Palette (.gpl)
        if (ext == "gpl" || trimmed.startsWith("GIMP Palette", ignoreCase = true)) {
            val (name, colors) = parseGimpPalette(text)
            if (colors.isNotEmpty() || trimmed.startsWith("GIMP Palette", ignoreCase = true)) {
                return name to colors
            }
        }

        // 2. JASC-PAL (.pal)
        if (trimmed.startsWith("JASC-PAL", ignoreCase = true)) {
            val colors = parseJascPal(text)
            if (colors.isNotEmpty()) return null to colors
        }

        // 3. Godot Resource (.tres) o sintaxis Godot dentro de .pallete/.palette
        if (ext == "tres" ||
            trimmed.startsWith("[gd_resource", ignoreCase = true) ||
            text.contains("PackedColorArray", ignoreCase = true) ||
            text.contains("PoolColorArray", ignoreCase = true)
        ) {
            val (name, colors) = parseGodotPalette(text)
            if (colors.isNotEmpty()) return name to colors
        }

        // 4. JSON (.json o JSON dentro de .pallete/.palette)
        if (ext == "json" || trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val (name, colors) = parseJsonPalette(text)
            if (colors.isNotEmpty()) return name to colors
        }

        // 5. Paint.NET / Lospec TXT
        if (ext == "txt") {
            val colors = parseTxtPalette(text)
            if (colors.isNotEmpty()) return null to colors
        }

        // 6. CSS variables / hex / rgb()
        if (ext == "css") {
            val colors = parseCssPalette(text)
            if (colors.isNotEmpty()) return null to colors
        }

        // 7. Genérico multi-formato para .pallete, .palette, .hex, .pal y otros archivos de texto
        val allowBare = ext in setOf("hex", "pallete", "palette", "pal", "txt")
        val generic = parseGenericPalette(text, allowBareHex = allowBare)
        if (generic.isEmpty()) {
            // Mantiene visibles archivos .pallete/.palette/.gpl creados o vaciados manualmente
            val isNamedEmpty = (ext == "pallete" || ext == "palette") &&
                text.lineSequence().any { it.trim().startsWith(";") }
            if (isNamedEmpty) {
                return extractCommentTitle(text) to emptyList()
            }
            return null
        }
        return extractCommentTitle(text) to generic
    }

    fun formatAsPalleteText(colors: List<String>, paletteName: String = "SVG Palette"): String {
        val clean = deduplicateCompactHexes(colors)
        return buildString {
            append("; ").append(paletteName).append('\n')
            clean.forEach { hex ->
                append(hex).append('\n')
            }
        }
    }

    fun isEditableTextFormat(formatLabel: String): Boolean {
        return formatLabel.uppercase() in setOf(
            "PALLETE", "PALETTE", "GPL", "HEX", "TXT", "JSON", "CSS"
        )
    }

    // Serializa una paleta editada al formato de texto correspondiente para guardarla en disco.
    fun formatForPaletteFile(
        colors: List<String>,
        paletteName: String,
        formatLabel: String
    ): String {
        val clean = deduplicateCompactHexes(colors)
        return when (formatLabel.uppercase()) {
            "GPL" -> formatAsGplText(clean, paletteName)
            "HEX", "TXT" -> buildString {
                clean.forEach { append(it).append('\n') }
            }
            "JSON" -> {
                val arr = JSONArray()
                clean.forEach { arr.put(it) }
                JSONObject().apply {
                    put("name", paletteName)
                    put("colors", arr)
                }.toString(2) + "\n"
            }
            "CSS" -> buildString {
                append(":root {\n")
                clean.forEachIndexed { idx, hex ->
                    append("  --color-").append(idx + 1).append(": ").append(hex).append(";\n")
                }
                append("}\n")
            }
            else -> formatAsPalleteText(clean, paletteName)
        }
    }

    fun formatAsGplText(colors: List<String>, paletteName: String = "SVG Palette"): String {
        val clean = deduplicateCompactHexes(colors)
        return buildString {
            append("GIMP Palette\n")
            append("Name: ").append(paletteName).append('\n')
            append("Columns: 8\n#\n")
            clean.forEach { hex ->
                val norm = SvgColorUtils.normalizeToRgbaHex(hex) ?: return@forEach
                val r = norm.substring(1, 3).toInt(16)
                val g = norm.substring(3, 5).toInt(16)
                val b = norm.substring(5, 7).toInt(16)
                append(r.toString().padStart(3))
                append(' ')
                append(g.toString().padStart(3))
                append(' ')
                append(b.toString().padStart(3))
                append('\t').append(hex).append('\n')
            }
        }
    }

    private fun parseGimpPalette(text: String): Pair<String?, List<String>> {
        var paletteName: String? = null
        val out = LinkedHashMap<String, String>()
        val rgbRegex = Regex("""^\s*(\d{1,3})\s+(\d{1,3})\s+(\d{1,3})(?:\s+.*)?$""")

        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("Name:", ignoreCase = true)) {
                val n = line.substringAfter(':').trim()
                if (n.isNotEmpty()) paletteName = n
                continue
            }
            if (line.startsWith("GIMP Palette", ignoreCase = true) ||
                line.startsWith("Columns:", ignoreCase = true)
            ) {
                continue
            }
            val m = rgbRegex.matchEntire(line) ?: continue
            val r = m.groupValues[1].toIntOrNull() ?: continue
            val g = m.groupValues[2].toIntOrNull() ?: continue
            val b = m.groupValues[3].toIntOrNull() ?: continue
            if (r in 0..255 && g in 0..255 && b in 0..255) {
                addCompactColor(out, SvgColorUtils.formatHex(r, g, b, 255, false))
            }
        }
        return paletteName to out.values.toList()
    }

    private fun parseJascPal(text: String): List<String> {
        val out = LinkedHashMap<String, String>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 3 || !lines[0].equals("JASC-PAL", ignoreCase = true)) return emptyList()

        val tripletRegex = Regex("""^(\d{1,3})\s+(\d{1,3})\s+(\d{1,3})(?:\s+(\d{1,3}))?$""")
        for (i in 3 until lines.size) {
            val m = tripletRegex.matchEntire(lines[i]) ?: continue
            val r = m.groupValues[1].toIntOrNull() ?: continue
            val g = m.groupValues[2].toIntOrNull() ?: continue
            val b = m.groupValues[3].toIntOrNull() ?: continue
            val a = m.groupValues[4].toIntOrNull() ?: 255
            if (r in 0..255 && g in 0..255 && b in 0..255 && a in 0..255) {
                addCompactColor(out, SvgColorUtils.formatHex(r, g, b, a, a < 255))
            }
        }
        return out.values.toList()
    }

    private fun parseGodotPalette(text: String): Pair<String?, List<String>> {
        val out = LinkedHashMap<String, String>()
        var name: String? = null
        val resNameMatch = Regex("""resource_name\s*=\s*"([^"]+)"""").find(text)
        if (resNameMatch != null) {
            name = resNameMatch.groupValues[1].trim().ifEmpty { null }
        }

        // PackedColorArray(r, g, b, a, ...) o PoolColorArray(...)
        val arrayRegex = Regex("""(?:PackedColorArray|PoolColorArray)\s*\(([\s\S]*?)\)""", RegexOption.IGNORE_CASE)
        val numRegex = Regex("""-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?""")
        for (arrMatch in arrayRegex.findAll(text)) {
            val nums = numRegex.findAll(arrMatch.groupValues[1])
                .mapNotNull { it.value.toFloatOrNull() }
                .toList()
            var idx = 0
            while (idx + 3 < nums.size) {
                val hex = floatRgbaToHex(nums[idx], nums[idx + 1], nums[idx + 2], nums[idx + 3])
                addCompactColor(out, hex)
                idx += 4
            }
        }

        // Color(r, g, b[, a]) y Color("#hex")
        val ctorNumRegex = Regex(
            """Color\s*\(\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)(?:\s*,\s*(-?\d+(?:\.\d+)?))?\s*\)"""
        )
        for (m in ctorNumRegex.findAll(text)) {
            val r = m.groupValues[1].toFloatOrNull() ?: continue
            val g = m.groupValues[2].toFloatOrNull() ?: continue
            val b = m.groupValues[3].toFloatOrNull() ?: continue
            val a = m.groupValues[4].toFloatOrNull() ?: 1f
            addCompactColor(out, floatRgbaToHex(r, g, b, a))
        }

        val ctorHexRegex = Regex("""Color(?:\.html)?\s*\(\s*["'](#?[0-9a-fA-F]{3,8})["']\s*\)""")
        for (m in ctorHexRegex.findAll(text)) {
            val rawHex = m.groupValues[1]
            SvgColorUtils.normalizeToRgbaHex(rawHex)?.let { addCompactColor(out, it) }
        }

        // Fallback para hexadecimales sueltos dentro del .tres
        val hexRegex = Regex("""#[0-9a-fA-F]{3,8}\b""")
        for (m in hexRegex.findAll(text)) {
            SvgColorUtils.normalizeToRgbaHex(m.value)?.let { addCompactColor(out, it) }
        }

        return name to out.values.toList()
    }

    private fun parseJsonPalette(text: String): Pair<String?, List<String>> {
        val out = LinkedHashMap<String, String>()
        var paletteName: String? = null

        fun inspectValue(v: Any?) {
            when (v) {
                is JSONArray -> {
                    for (i in 0 until v.length()) inspectValue(v.opt(i))
                }
                is JSONObject -> {
                    if (paletteName == null) {
                        val candidate = v.optString("name", "").ifBlank { v.optString("title", "") }
                        if (candidate.isNotBlank()) paletteName = candidate.trim()
                    }
                    if (v.has("r") && v.has("g") && v.has("b")) {
                        val r = v.optDouble("r", Double.NaN)
                        val g = v.optDouble("g", Double.NaN)
                        val b = v.optDouble("b", Double.NaN)
                        val a = v.optDouble("a", Double.NaN)
                        if (!r.isNaN() && !g.isNaN() && !b.isNaN()) {
                            val isFloat01 = r <= 1.0 && g <= 1.0 && b <= 1.0 &&
                                (r < 1.0 || g < 1.0 || b < 1.0 || (a.isNaN() || a <= 1.0)) &&
                                (r != r.toInt().toDouble() || g != g.toInt().toDouble() || b != b.toInt().toDouble())
                            if (isFloat01) {
                                addCompactColor(
                                    out,
                                    floatRgbaToHex(
                                        r.toFloat(),
                                        g.toFloat(),
                                        b.toFloat(),
                                        if (a.isNaN()) 1f else a.toFloat()
                                    )
                                )
                            } else {
                                val alphaInt = if (a.isNaN()) 255 else if (a <= 1.0 && a > 0.0 && a != 1.0) (a * 255.0).roundToInt() else a.roundToInt()
                                addCompactColor(
                                    out,
                                    SvgColorUtils.formatHex(
                                        r.roundToInt(),
                                        g.roundToInt(),
                                        b.roundToInt(),
                                        alphaInt,
                                        alphaInt < 255
                                    )
                                )
                            }
                        }
                    }
                    val keys = v.keys()
                    while (keys.hasNext()) {
                        inspectValue(v.opt(keys.next()))
                    }
                }
                is String -> {
                    parseColorLiteral(v, allowBareHex = true)?.let { addCompactColor(out, it) }
                }
            }
        }

        val trimmed = text.trim()
        runCatching {
            if (trimmed.startsWith("[")) {
                inspectValue(JSONArray(trimmed))
            } else if (trimmed.startsWith("{")) {
                inspectValue(JSONObject(trimmed))
            }
        }
        return paletteName to out.values.toList()
    }

    private fun parseTxtPalette(text: String): List<String> {
        val out = LinkedHashMap<String, String>()
        val isPaintNetHeader = text.contains("paint.net", ignoreCase = true)

        for (rawLine in text.lines()) {
            val withoutSemi = rawLine.substringBefore(';').substringBefore("//").trim()
            if (withoutSemi.isEmpty()) continue

            // Paint.NET: 8 dígitos hex sin '#' en orden AARRGGBB (p. ej. FF18C8E8)
            if (Regex("""^[0-9a-fA-F]{8}$""").matches(withoutSemi)) {
                val aa = withoutSemi.substring(0, 2).uppercase()
                val rrggbb = withoutSemi.substring(2, 8).uppercase()
                val rgba = "#$rrggbb$aa"
                addCompactColor(out, rgba)
                continue
            }

            if (isPaintNetHeader && withoutSemi.startsWith("#") && withoutSemi.length == 9 &&
                Regex("""^#[0-9a-fA-F]{8}$""").matches(withoutSemi)
            ) {
                val aa = withoutSemi.substring(1, 3).uppercase()
                val rrggbb = withoutSemi.substring(3, 9).uppercase()
                addCompactColor(out, "#$rrggbb$aa")
                continue
            }

            parseGenericLineInto(withoutSemi, allowBareHex = true, out = out)
        }
        return out.values.toList()
    }

    private fun parseCssPalette(text: String): List<String> {
        val out = LinkedHashMap<String, String>()
        val stripped = text.replace(Regex("""/\*[\s\S]*?\*/"""), " ")
        for (rawPart in stripped.split(Regex("""[;\r\n]+"""))) {
            val clean = rawPart.trim()
            if (clean.isEmpty()) continue
            parseGenericLineInto(clean, allowBareHex = false, out = out)
        }
        return out.values.toList()
    }

    private fun parseGenericPalette(text: String, allowBareHex: Boolean): List<String> {
        val out = LinkedHashMap<String, String>()
        for (rawLine in text.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith(";") || trimmed.startsWith("//")) continue
            // En GIMP/Lospec, "# Comentario" (con espacio o sin hex) es comentario; "#RRGGBB" es color.
            if (trimmed.startsWith("#") && parseColorLiteral(trimmed.split(Regex("""\s+""")).first(), false) == null) {
                continue
            }
            val cleanLine = rawLine.substringBefore(';').substringBefore("//").trim()
            if (cleanLine.isEmpty()) continue
            parseGenericLineInto(cleanLine, allowBareHex, out)
        }
        return out.values.toList()
    }

    private fun parseGenericLineInto(
        line: String,
        allowBareHex: Boolean,
        out: LinkedHashMap<String, String>
    ) {
        // 1. Códigos hexadecimales explícitos #RGB, #RRGGBB, #RRGGBBAA o 0xRRGGBB
        val hashHexRegex = Regex("""#[0-9a-fA-F]{3}(?:[0-9a-fA-F]{3}(?:[0-9a-fA-F]{2})?)?\b""")
        var matchedExplicit = false
        for (m in hashHexRegex.findAll(line)) {
            SvgColorUtils.normalizeToRgbaHex(m.value)?.let {
                addCompactColor(out, it)
                matchedExplicit = true
            }
        }
        val zeroXRegex = Regex("""\b0x([0-9a-fA-F]{6}|[0-9a-fA-F]{8})\b""", RegexOption.IGNORE_CASE)
        for (m in zeroXRegex.findAll(line)) {
            val digits = m.groupValues[1]
            val rgba = if (digits.length == 8) {
                "#${digits.substring(2, 8)}${digits.substring(0, 2)}"
            } else {
                "#$digits"
            }
            SvgColorUtils.normalizeToRgbaHex(rgba)?.let {
                addCompactColor(out, it)
                matchedExplicit = true
            }
        }

        // 2. CSS rgb(...) / rgba(...)
        val rgbFnRegex = Regex(
            """rgba?\(\s*(\d{1,3})\s*[,\s]\s*(\d{1,3})\s*[,\s]\s*(\d{1,3})(?:\s*[,/]\s*(\d+(?:\.\d+)?%?))?\s*\)""",
            RegexOption.IGNORE_CASE
        )
        for (m in rgbFnRegex.findAll(line)) {
            val r = m.groupValues[1].toIntOrNull() ?: continue
            val g = m.groupValues[2].toIntOrNull() ?: continue
            val b = m.groupValues[3].toIntOrNull() ?: continue
            val rawA = m.groupValues[4].trim()
            val a = when {
                rawA.isEmpty() -> 255
                rawA.endsWith("%") -> ((rawA.dropLast(1).toFloatOrNull() ?: 100f) / 100f * 255f).roundToInt()
                else -> {
                    val f = rawA.toFloatOrNull() ?: 1f
                    if (f <= 1f) (f * 255f).roundToInt() else f.roundToInt()
                }
            }
            if (r in 0..255 && g in 0..255 && b in 0..255) {
                addCompactColor(out, SvgColorUtils.formatHex(r, g, b, a.coerceIn(0, 255), a < 255))
                matchedExplicit = true
            }
        }

        // 3. Godot Color(r, g, b[, a]) en líneas sueltas
        val godotCtorRegex = Regex(
            """Color\s*\(\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)(?:\s*,\s*(-?\d+(?:\.\d+)?))?\s*\)"""
        )
        for (m in godotCtorRegex.findAll(line)) {
            val r = m.groupValues[1].toFloatOrNull() ?: continue
            val g = m.groupValues[2].toFloatOrNull() ?: continue
            val b = m.groupValues[3].toFloatOrNull() ?: continue
            val a = m.groupValues[4].toFloatOrNull() ?: 1f
            addCompactColor(out, floatRgbaToHex(r, g, b, a))
            matchedExplicit = true
        }
        if (matchedExplicit) return

        // 4. Tripletas numéricas RGB / RGBA (enteros 0..255 o floats 0.0..1.0)
        val numLineRegex = Regex(
            """^\s*(-?\d+(?:\.\d+)?)\s*[,\s]\s*(-?\d+(?:\.\d+)?)\s*[,\s]\s*(-?\d+(?:\.\d+)?)(?:\s*[,\s]\s*(-?\d+(?:\.\d+)?))?(?:\s+.*)?$"""
        )
        val numMatch = numLineRegex.matchEntire(line)
        if (numMatch != null) {
            val s1 = numMatch.groupValues[1]
            val s2 = numMatch.groupValues[2]
            val s3 = numMatch.groupValues[3]
            val s4 = numMatch.groupValues[4]
            val hasDecimal = s1.contains('.') || s2.contains('.') || s3.contains('.') || s4.contains('.')
            val f1 = s1.toFloatOrNull()
            val f2 = s2.toFloatOrNull()
            val f3 = s3.toFloatOrNull()
            val f4 = s4.toFloatOrNull()
            if (f1 != null && f2 != null && f3 != null) {
                if (hasDecimal && f1 in 0f..1f && f2 in 0f..1f && f3 in 0f..1f && (f4 == null || f4 in 0f..1f)) {
                    addCompactColor(out, floatRgbaToHex(f1, f2, f3, f4 ?: 1f))
                    return
                }
                val r = f1.roundToInt()
                val g = f2.roundToInt()
                val b = f3.roundToInt()
                val a = if (f4 != null) {
                    if (hasDecimal && f4 <= 1f) (f4 * 255f).roundToInt() else f4.roundToInt()
                } else {
                    255
                }
                if (r in 0..255 && g in 0..255 && b in 0..255 && a in 0..255) {
                    addCompactColor(out, SvgColorUtils.formatHex(r, g, b, a, a < 255))
                    return
                }
            }
        }

        // 5. Hexadecimales sin '#' (p. ej. "8B9BB4" o "18C8E8FF" en .hex/.pallete)
        if (allowBareHex) {
            val bareRegex = Regex("""\b([0-9a-fA-F]{6}|[0-9a-fA-F]{8})\b""")
            for (m in bareRegex.findAll(line)) {
                SvgColorUtils.normalizeToRgbaHex("#${m.groupValues[1]}")?.let {
                    addCompactColor(out, it)
                }
            }
        }
    }

    private fun parseColorLiteral(token: String, allowBareHex: Boolean): String? {
        val t = token.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("#")) {
            return SvgColorUtils.normalizeToRgbaHex(t)
        }
        if (allowBareHex && Regex("""^[0-9a-fA-F]{3}([0-9a-fA-F]{3}([0-9a-fA-F]{2})?)?$""").matches(t)) {
            return SvgColorUtils.normalizeToRgbaHex("#$t")
        }
        val rgbMatch = Regex(
            """rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})(?:\s*,\s*(\d+(?:\.\d+)?))?\s*\)""",
            RegexOption.IGNORE_CASE
        ).matchEntire(t)
        if (rgbMatch != null) {
            val r = rgbMatch.groupValues[1].toIntOrNull() ?: return null
            val g = rgbMatch.groupValues[2].toIntOrNull() ?: return null
            val b = rgbMatch.groupValues[3].toIntOrNull() ?: return null
            val aF = rgbMatch.groupValues[4].toFloatOrNull() ?: 1f
            val a = if (aF <= 1f) (aF * 255f).roundToInt() else aF.roundToInt()
            if (r in 0..255 && g in 0..255 && b in 0..255) {
                return SvgColorUtils.formatHex(r, g, b, a.coerceIn(0, 255), true)
            }
        }
        return null
    }

    private fun parseAcoBinary(bytes: ByteArray): List<String> {
        if (bytes.size < 4) return emptyList()
        var offset = 0

        fun readU16(): Int {
            val v = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            offset += 2
            return v
        }

        fun readU32(): Int {
            val v = ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
            offset += 4
            return v
        }

        fun readSection(): List<String> {
            if (offset + 4 > bytes.size) return emptyList()
            val version = readU16()
            val count = readU16()
            if ((version != 1 && version != 2) || count <= 0 || count > 4096) return emptyList()
            val out = LinkedHashMap<String, String>()
            for (i in 0 until count) {
                if (offset + 10 > bytes.size) break
                val colorSpace = readU16()
                val w = readU16()
                val x = readU16()
                val y = readU16()
                readU16() // z
                when (colorSpace) {
                    0 -> { // RGB 0..65535
                        val r = (w / 257.0).roundToInt().coerceIn(0, 255)
                        val g = (x / 257.0).roundToInt().coerceIn(0, 255)
                        val b = (y / 257.0).roundToInt().coerceIn(0, 255)
                        addCompactColor(out, SvgColorUtils.formatHex(r, g, b, 255, false))
                    }
                    1 -> { // HSB 0..65535
                        val hue = (w / 65535f) * 360f
                        val sat = x / 65535f
                        val bri = y / 65535f
                        addCompactColor(
                            out,
                            SvgColorUtils.hsvaToHex(SvgColorUtils.HsvaColor(hue, sat, bri, 1f), false)
                        )
                    }
                    8 -> { // Grayscale 0..10000
                        val g = ((w.coerceIn(0, 10000) / 10000.0) * 255.0).roundToInt().coerceIn(0, 255)
                        addCompactColor(out, SvgColorUtils.formatHex(g, g, g, 255, false))
                    }
                }
                if (version == 2) {
                    if (offset + 4 > bytes.size) break
                    val nameLen = readU32()
                    val skipBytes = (nameLen * 2).coerceAtLeast(0)
                    if (offset + skipBytes > bytes.size) break
                    offset += skipBytes
                }
            }
            return out.values.toList()
        }

        val v1 = readSection()
        if (offset + 4 <= bytes.size) {
            val v2 = readSection()
            if (v2.isNotEmpty()) return v2
        }
        return v1
    }

    private fun parseAseBinary(bytes: ByteArray): List<String> {
        if (bytes.size < 12 || !startsWithAscii(bytes, "ASEF")) return emptyList()
        var offset = 8

        fun readU16(): Int {
            val v = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            offset += 2
            return v
        }

        fun readU32(): Int {
            val v = ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
            offset += 4
            return v
        }

        fun readF32(): Float {
            return java.lang.Float.intBitsToFloat(readU32())
        }

        val numBlocks = readU32().coerceIn(0, 4096)
        val out = LinkedHashMap<String, String>()

        for (i in 0 until numBlocks) {
            if (offset + 6 > bytes.size) break
            val blockType = readU16()
            val blockLen = readU32()
            if (blockLen < 0 || offset + blockLen > bytes.size) break
            val blockEnd = offset + blockLen
            if (blockType == 0x0001 && offset + 2 <= blockEnd) {
                val nameLen = readU16()
                offset += (nameLen * 2).coerceAtLeast(0)
                if (offset + 4 <= blockEnd) {
                    val model = String(bytes, offset, 4, Charsets.US_ASCII)
                    offset += 4
                    when (model) {
                        "RGB " -> if (offset + 12 <= blockEnd) {
                            addCompactColor(
                                out,
                                floatRgbaToHex(readF32(), readF32(), readF32(), 1f)
                            )
                        }
                        "GRAY" -> if (offset + 4 <= blockEnd) {
                            val v = readF32()
                            addCompactColor(out, floatRgbaToHex(v, v, v, 1f))
                        }
                        "CMYK" -> if (offset + 16 <= blockEnd) {
                            val c = readF32().coerceIn(0f, 1f)
                            val m = readF32().coerceIn(0f, 1f)
                            val y = readF32().coerceIn(0f, 1f)
                            val k = readF32().coerceIn(0f, 1f)
                            addCompactColor(
                                out,
                                floatRgbaToHex(
                                    (1f - c) * (1f - k),
                                    (1f - m) * (1f - k),
                                    (1f - y) * (1f - k),
                                    1f
                                )
                            )
                        }
                    }
                }
            }
            offset = blockEnd
        }
        return out.values.toList()
    }

    private fun parseRiffPalBinary(bytes: ByteArray): List<String> {
        var offset = 12
        val out = LinkedHashMap<String, String>()
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = (bytes[offset + 4].toInt() and 0xFF) or
                ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 7].toInt() and 0xFF) shl 24)
            offset += 8
            if (chunkId == "data" && offset + 4 <= bytes.size) {
                val count = ((bytes[offset + 2].toInt() and 0xFF) or
                    ((bytes[offset + 3].toInt() and 0xFF) shl 8)).coerceIn(0, 4096)
                var entryOffset = offset + 4
                for (i in 0 until count) {
                    if (entryOffset + 4 > bytes.size) break
                    val r = bytes[entryOffset].toInt() and 0xFF
                    val g = bytes[entryOffset + 1].toInt() and 0xFF
                    val b = bytes[entryOffset + 2].toInt() and 0xFF
                    addCompactColor(out, SvgColorUtils.formatHex(r, g, b, 255, false))
                    entryOffset += 4
                }
                break
            }
            offset += chunkSize.coerceAtLeast(0)
            if (chunkSize % 2 == 1) offset++
        }
        return out.values.toList()
    }

    private fun floatRgbaToHex(r: Float, g: Float, b: Float, a: Float): String {
        val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val ai = (a.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return SvgColorUtils.formatHex(ri, gi, bi, ai, ai < 255)
    }

    private fun addCompactColor(out: LinkedHashMap<String, String>, rawOrNorm: String) {
        val norm = SvgColorUtils.normalizeToRgbaHex(rawOrNorm) ?: return
        val compact = SvgColorUtils.toCompactDisplayHex(norm)
        val key = compact.lowercase()
        if (!out.containsKey(key)) {
            out[key] = compact
        }
    }

    private fun deduplicateCompactHexes(colors: List<String>): List<String> {
        val out = LinkedHashMap<String, String>()
        colors.forEach { addCompactColor(out, it) }
        return out.values.toList()
    }

    private fun extractCommentTitle(text: String): String? {
        for (line in text.lineSequence().take(6)) {
            val trimmed = line.trim()
            if (trimmed.startsWith(";Palette Name:", ignoreCase = true) ||
                trimmed.startsWith("; Name:", ignoreCase = true)
            ) {
                return trimmed.substringAfter(':').trim().ifBlank { null }
            }
        }
        return null
    }

    private fun startsWithAscii(bytes: ByteArray, magic: String): Boolean {
        if (bytes.size < magic.length) return false
        for (i in magic.indices) {
            if (bytes[i] != magic[i].code.toByte()) return false
        }
        return true
    }

    private fun decodeUtf8StrippingBom(bytes: ByteArray): String {
        val start = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            3
        } else {
            0
        }
        return String(bytes, start, bytes.size - start, Charsets.UTF_8)
    }
}
