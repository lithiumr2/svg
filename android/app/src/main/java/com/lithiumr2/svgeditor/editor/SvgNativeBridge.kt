package com.lithiumr2.svgeditor.editor

import org.json.JSONArray
import org.json.JSONObject

// Atributo de un nodo SVG extraído por el analizador nativo/Kotlin.
data class SvgAttribute(
    val name: String,
    val value: String
)

data class SvgLayerNode(
    val tag: String,
    val id: String,
    val startLine: Int,
    val endLine: Int,
    val depth: Int,
    val hidden: Boolean,
    val selfClosing: Boolean,
    val index: Int = 0,
    val parentIndex: Int = -1,
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val openTagEndOffset: Int = 0,
    val closeTagStartOffset: Int = -1,
    val multilineTag: Boolean = false,
    val textContent: String = "",
    val attributes: List<SvgAttribute> = emptyList()
)

data class FoldRegion(
    val startLine: Int,
    val endLine: Int,
    val label: String,
    val kind: String
)

data class SvgMetrics(
    val nodeCount: Int = 0,
    val lineCount: Int = 1,
    val byteCount: Int = 0
)

data class NativeSvgAnalysis(
    val valid: Boolean,
    val errorLine: Int,
    val errorCol: Int,
    val errorMessage: String,
    val metrics: SvgMetrics,
    val viewBox: ViewBoxBounds,
    val layers: List<SvgLayerNode>,
    val folds: List<FoldRegion>,
    val hexColors: List<HexColorSpan>
)

// Puente JNI hacia el motor nativo C++ "svgengine".
// Carga la librería compartida .so una sola vez y traduce cadenas JSON/XML entre C++ y Kotlin.
// Las funciones `external fun` enlazan directamente con los símbolos C++ `Java_..._SvgNativeBridge_*`.
object SvgNativeBridge {
    init {
        System.loadLibrary("svgengine")
    }

    private external fun nativeAnalyzeSvg(svgCode: String): String
    private external fun nativeFormatSvg(svgCode: String, minify: Boolean): String
    private external fun nativeFormatSvgWithIndent(svgCode: String, minify: Boolean, indentWidth: Int): String
    private external fun nativeCleanSvgCopy(svgCode: String, indentWidth: Int): String
    private external fun nativeScanHexColors(svgCode: String): String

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
            val attrsArr = item.optJSONArray("attrs")
            val attrsList = if (attrsArr != null) {
                ArrayList<SvgAttribute>(attrsArr.length()).apply {
                    for (a in 0 until attrsArr.length()) {
                        val attrObj = attrsArr.getJSONObject(a)
                        add(
                            SvgAttribute(
                                name = attrObj.optString("name", ""),
                                value = attrObj.optString("value", "")
                            )
                        )
                    }
                }
            } else {
                emptyList()
            }
            layers.add(
                SvgLayerNode(
                    tag = item.getString("tag"),
                    id = item.optString("id", ""),
                    startLine = item.getInt("startLine"),
                    endLine = item.getInt("endLine"),
                    depth = item.getInt("depth"),
                    hidden = item.getBoolean("hidden"),
                    selfClosing = item.getBoolean("selfClosing"),
                    index = item.optInt("index", i),
                    parentIndex = item.optInt("parentIndex", -1),
                    startOffset = item.optInt("startOffset", 0),
                    endOffset = item.optInt("endOffset", 0),
                    openTagEndOffset = item.optInt("openTagEndOffset", 0),
                    closeTagStartOffset = item.optInt("closeTagStartOffset", -1),
                    multilineTag = item.optBoolean("multilineTag", false),
                    textContent = item.optString("textContent", ""),
                    attributes = attrsList
                )
            )
        }

        val foldsArr = root.optJSONArray("folds")
        val folds = ArrayList<FoldRegion>(foldsArr?.length() ?: 0)
        if (foldsArr != null) {
            for (i in 0 until foldsArr.length()) {
                val item = foldsArr.getJSONObject(i)
                folds.add(
                    FoldRegion(
                        startLine = item.getInt("startLine"),
                        endLine = item.getInt("endLine"),
                        label = item.optString("label", ""),
                        kind = item.optString("kind", "tag")
                    )
                )
            }
        }

        val hexColors = parseHexArray(root.optJSONArray("hexColors"))

        return NativeSvgAnalysis(
            valid = root.getBoolean("valid"),
            errorLine = root.optInt("errorLine", 1),
            errorCol = root.optInt("errorCol", 1),
            errorMessage = root.optString("errorMessage", ""),
            metrics = SvgMetrics(
                nodeCount = root.optInt("nodeCount", 0),
                lineCount = root.optInt("lineCount", 1),
                byteCount = root.optInt("byteCount", 0)
            ),
            viewBox = viewBox,
            layers = layers,
            folds = folds,
            hexColors = hexColors
        )
    }

    fun scanHexColors(svgCode: String): List<HexColorSpan> {
        val raw = nativeScanHexColors(svgCode)
        return parseHexArray(JSONArray(raw))
    }

    private fun parseHexArray(arr: JSONArray?): List<HexColorSpan> {
        if (arr == null) return emptyList()
        val list = ArrayList<HexColorSpan>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            list.add(
                HexColorSpan(
                    raw = item.getString("raw"),
                    normalizedRgbaHex = item.getString("normalized"),
                    startOffset = item.getInt("startOffset"),
                    endOffset = item.getInt("endOffset"),
                    line = item.getInt("line"),
                    hasExplicitAlpha = item.optBoolean("hasAlpha", false)
                )
            )
        }
        return list
    }

    fun format(svgCode: String, minify: Boolean, indentWidth: Int = 2): String {
        return nativeFormatSvgWithIndent(svgCode, minify, indentWidth)
    }

    fun cleanCopy(svgCode: String, indentWidth: Int = 2): String {
        return nativeCleanSvgCopy(svgCode, indentWidth)
    }
}
