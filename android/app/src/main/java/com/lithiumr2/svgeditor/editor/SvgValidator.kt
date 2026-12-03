package com.lithiumr2.svgeditor.editor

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
        val viewBox: ViewBoxBounds,
        val metrics: SvgMetrics,
        val layers: List<SvgLayerNode>
    ) : SvgValidationResult

    data class Invalid(
        val line: Int,
        val message: String,
        val metrics: SvgMetrics,
        val layers: List<SvgLayerNode>
    ) : SvgValidationResult
}

object SvgValidator {

    // Delega el análisis léxico/estructural al motor nativo en C++ (JNI)
    // conservando métricas y árbol de capas incluso cuando el XML está incompleto.
    fun analyze(raw: String): SvgValidationResult {
        val analysis = SvgNativeBridge.analyze(raw)
        return if (analysis.valid) {
            SvgValidationResult.Valid(
                svgCode = raw.trim(),
                viewBox = analysis.viewBox,
                metrics = analysis.metrics,
                layers = analysis.layers
            )
        } else {
            SvgValidationResult.Invalid(
                line = analysis.errorLine,
                message = analysis.errorMessage.ifBlank { "Sintaxis XML incompleta" },
                metrics = analysis.metrics,
                layers = analysis.layers
            )
        }
    }

    // Alterna display="none" en la línea de apertura de la capa seleccionada.
    fun toggleLayerVisibility(source: String, startLine: Int): String {
        val lines = source.split('\n').toMutableList()
        val idx = (startLine - 1).coerceIn(0, lines.lastIndex)
        val line = lines[idx]

        val displayRegex = Regex("""\s+display\s*=\s*("none"|'none')""", RegexOption.IGNORE_CASE)
        lines[idx] = if (displayRegex.containsMatchIn(line)) {
            displayRegex.replace(line, "")
        } else {
            when {
                line.contains("/>") -> line.replaceFirst("/>", """ display="none" />""")
                line.contains(">") -> line.replaceFirst(">", """ display="none">""")
                else -> line
            }
        }
        return lines.joinToString("\n")
    }

    // Duplica un elemento completo (una línea o un bloque <g>...</g> multilínea) debajo del original.
    fun duplicateLayerBlock(source: String, startLine: Int, endLine: Int): String {
        val lines = source.split('\n').toMutableList()
        val from = (startLine - 1).coerceIn(0, lines.lastIndex)
        val to = (endLine - 1).coerceIn(from, lines.lastIndex)
        val block = lines.subList(from, to + 1).toList()
        lines.addAll(to + 1, block)
        return lines.joinToString("\n")
    }
}
