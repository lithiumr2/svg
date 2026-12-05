package com.lithiumr2.svgeditor.editor

data class SvgTemplatePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val code: String
)

data class MinimalSvgTemplateResult(
    val code: String,
    val cursorOffset: Int
)

object SvgTemplates {
    const val DEFAULT_FILE_NAME = "untitled.svg"
    const val DEFAULT_VIEWBOX = "0 0 32 32"

    // Normaliza el nombre base editable eliminando diagonales y cualquier sufijo ".svg" repetido.
    fun normalizeSvgStem(raw: String): String {
        var clean = raw.replace('/', '_')
        while (clean.lowercase().endsWith(".svg")) {
            clean = clean.dropLast(4)
        }
        return clean
    }

    fun buildSvgFileName(rawStem: String): String {
        val clean = normalizeSvgStem(rawStem.trim()).trimEnd('.', ' ')
        return if (clean.isEmpty()) "" else "$clean.svg"
    }

    fun suggestDefaultSvgStem(existingNamesLower: Set<String>): String {
        var idx = 1
        while (existingNamesLower.contains("svg_$idx.svg")) {
            idx++
        }
        return "svg_$idx"
    }

    // Genera el esqueleto mínimo (<svg xmlns="http://www.w3.org/2000/svg" ...>\n\n</svg>)
    // con el cursor posicionado exactamente en la línea central vacía.
    fun buildMinimalSvgDocument(
        viewBox: String = DEFAULT_VIEWBOX,
        width: String = "",
        height: String = ""
    ): MinimalSvgTemplateResult {
        val cleanViewBox = viewBox.trim().replace("\"", "").ifEmpty { DEFAULT_VIEWBOX }
        val cleanWidth = width.trim().replace("\"", "")
        val cleanHeight = height.trim().replace("\"", "")

        val openTag = buildString {
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"")
            append(cleanViewBox)
            append('"')
            if (cleanWidth.isNotEmpty()) {
                append(" width=\"")
                append(cleanWidth)
                append('"')
            }
            if (cleanHeight.isNotEmpty()) {
                append(" height=\"")
                append(cleanHeight)
                append('"')
            }
            append('>')
        }
        val code = "$openTag\n\n</svg>"
        return MinimalSvgTemplateResult(
            code = code,
            cursorOffset = openTag.length + 1
        )
    }

    val STARTER_TEMPLATE = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" width="32" height="32" fill="none">
  <g id="marco">
    <rect id="frame" x="3" y="3" width="26" height="26" rx="2" stroke="#e0e0e0" stroke-width="1.5" />
  </g>
  <g id="reticula">
    <circle id="core" cx="16" cy="16" r="7" stroke="#ffffff" stroke-width="1.5" />
    <path id="crosshair" d="M16 5 V9 M16 23 V27 M5 16 H9 M23 16 H27" stroke="#999999" stroke-width="1.5" stroke-linecap="round" />
  </g>
</svg>
    """.trimIndent()

    val PRESETS = listOf(
        SvgTemplatePreset(
            id = "16",
            label = "16×16",
            subtitle = "Icono compacto (viewBox 0 0 16 16)",
            code = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 16 16" fill="none">
  <rect id="bounds" x="2" y="2" width="12" height="12" rx="1.5" stroke="#e0e0e0" stroke-width="1.25" />
  <path id="mark" d="M5 8 H11" stroke="#ffffff" stroke-width="1.25" stroke-linecap="round" />
</svg>
            """.trimIndent()
        ),
        SvgTemplatePreset(
            id = "32",
            label = "32×32",
            subtitle = "Estándar UI (viewBox 0 0 32 32)",
            code = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" fill="none">
  <g id="capa">
    <path id="shape" d="M6 16 H26" stroke="#ffffff" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
  </g>
</svg>
            """.trimIndent()
        ),
        SvgTemplatePreset(
            id = "64",
            label = "64×64",
            subtitle = "Lienzo detallado (viewBox 0 0 64 64)",
            code = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" fill="none">
  <rect id="panel" x="6" y="6" width="52" height="52" rx="4" stroke="#999999" stroke-width="1.5" />
  <circle id="ring" cx="32" cy="32" r="14" stroke="#ffffff" stroke-width="2" />
</svg>
            """.trimIndent()
        ),
        SvgTemplatePreset(
            id = "sprite",
            label = "Sprite <g>",
            subtitle = "Grupos organizados por capas",
            code = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" fill="none">
  <g id="layer-base">
    <rect id="bg-box" x="4" y="4" width="24" height="24" rx="3" stroke="#666666" stroke-width="1.5" />
  </g>
  <g id="layer-accent">
    <circle id="dot" cx="16" cy="16" r="5" fill="#e0e0e0" />
  </g>
</svg>
            """.trimIndent()
        )
    )

    data class StructuralSnippet(
        val id: String,
        val label: String,
        val subtitle: String,
        val code: String
    )

    val STRUCTURAL_SNIPPETS = listOf(
        StructuralSnippet(
            id = "group-id",
            label = "<g id=\"grupo\">",
            subtitle = "Contenedor agrupado con identificador",
            code = "<g id=\"grupo\">\n  \n</g>"
        ),
        StructuralSnippet(
            id = "defs-gradient",
            label = "<defs> linearGradient",
            subtitle = "Degradado lineal reutilizable",
            code = """
<defs>
  <linearGradient id="grad1" x1="0%" y1="0%" x2="100%" y2="100%">
    <stop offset="0%" stop-color="#e0e0e0" />
    <stop offset="100%" stop-color="#404040" />
  </linearGradient>
</defs>
            """.trimIndent()
        ),
        StructuralSnippet(
            id = "defs-clip",
            label = "<defs> clipPath",
            subtitle = "Máscara de recorte vectorial",
            code = """
<defs>
  <clipPath id="clip1">
    <rect x="0" y="0" width="32" height="32" rx="4" />
  </clipPath>
</defs>
            """.trimIndent()
        ),
        StructuralSnippet(
            id = "circle-shape",
            label = "<circle />",
            subtitle = "Círculo centrado básico",
            code = """<circle cx="16" cy="16" r="8" fill="none" stroke="#e0e0e0" stroke-width="1.5" />"""
        ),
        StructuralSnippet(
            id = "rect-shape",
            label = "<rect />",
            subtitle = "Rectángulo con bordes redondeados",
            code = """<rect x="4" y="4" width="24" height="24" rx="3" fill="none" stroke="#e0e0e0" stroke-width="1.5" />"""
        ),
        StructuralSnippet(
            id = "path-shape",
            label = "<path />",
            subtitle = "Trazo vectorial editable",
            code = """<path d="M4 16 L16 4 L28 16" fill="none" stroke="#e0e0e0" stroke-width="1.5" stroke-linecap="round" />"""
        )
    )
}
