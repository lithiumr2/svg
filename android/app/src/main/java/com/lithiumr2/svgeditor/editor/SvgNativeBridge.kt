package com.lithiumr2.svgeditor.editor

import org.json.JSONObject

data class SvgLayerNode(
    val tag: String,
    val id: String,
    val startLine: Int,
    val endLine: Int,
    val depth: Int,
    val hidden: Boolean,
    val selfClosing: Boolean
)

data class SvgMetrics(
    val nodeCount: Int = 0,
    val lineCount: Int = 1,
    val byteCount: Int = 0
)

data class NativeSvgAnalysis(
    val valid: Boolean,
    val errorLine: Int,
    val errorMessage: String,
    val metrics: SvgMetrics,
    val viewBox: ViewBoxBounds,
    val layers: List<SvgLayerNode>
)

// Puente JNI hacia la librería C++ "svgengine".
// Se encarga de cargar el .so una sola vez y convertir el JSON nativo a modelos Kotlin.
object SvgNativeBridge {
    init {
        System.loadLibrary("svgengine")
    }

    private external fun nativeAnalyzeSvg(svgCode: String): String
    private external fun nativeFormatSvg(svgCode: String, minify: Boolean): String

    fun analyze(svgCode: String): NativeSvgAnalysis {
        val rawJson = nativeAnalyzeSvg(svgCode)
        val root = JSONObject(rawJson)

        val vbObj = root.getJSONObject("viewBox")
        val viewBox = ViewBoxBounds(
            minX = vbObj.optDouble("minX", 0.0).toFloat(),
            minY = vbObj.optDouble("minY", 0.0).toFloat(),
            width = vbObj.optDouble("width", 32.0).toFloat().coerceAtLeast(1f),
            height = vbObj.optDouble("height", 32.0).toFloat().coerceAtLeast(1f)
        )

        val layersArr = root.getJSONArray("nodes")
        val layers = ArrayList<SvgLayerNode>(layersArr.length())
        for (i in 0 until layersArr.length()) {
            val item = layersArr.getJSONObject(i)
            layers.add(
                SvgLayerNode(
                    tag = item.getString("tag"),
                    id = item.optString("id", ""),
                    startLine = item.getInt("startLine"),
                    endLine = item.getInt("endLine"),
                    depth = item.getInt("depth"),
                    hidden = item.getBoolean("hidden"),
                    selfClosing = item.getBoolean("selfClosing")
                )
            )
        }

        return NativeSvgAnalysis(
            valid = root.getBoolean("valid"),
            errorLine = root.optInt("errorLine", 1),
            errorMessage = root.optString("errorMessage", ""),
            metrics = SvgMetrics(
                nodeCount = root.optInt("nodeCount", 0),
                lineCount = root.optInt("lineCount", 1),
                byteCount = root.optInt("byteCount", 0)
            ),
            viewBox = viewBox,
            layers = layers
        )
    }

    fun format(svgCode: String, minify: Boolean): String {
        return nativeFormatSvg(svgCode, minify)
    }
}
