package com.lithiumr2.svgeditor.editor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CachedTabState(
    val uriString: String,
    val foldedLines: Set<Int> = emptySet()
)

data class FolderSessionCache(
    val openTabs: List<CachedTabState> = emptyList(),
    val activeFileUri: String? = null,
    val expandedFolderUris: Set<String> = emptySet()
)

// Preferencias completas de la aplicación persistidas exclusivamente en filesDir.
data class EditorPreferences(
    val canvasBgId: String = CanvasBackground.DARK.id,
    val showGrid: Boolean = false,
    val gridStep: Double = 8.0,
    val gridOpacity: Double = 0.14,
    val gridStrokeWidth: Double = 0.5,
    val showCoordsCursor: Boolean = true,
    val showCenterAxes: Boolean = true,
    val showSymmetryGuides: Boolean = false,
    val previewFraction: Float = 0.40f,
    val fontSizeSp: Int = 13,
    val tabWidth: Int = 2,
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
    val autosaveEnabled: Boolean = true,
    val autosaveIntervalMs: Long = 500L,
    val renderDebounceMs: Long = 100L,
    val useNativeCppEngine: Boolean = true
)

data class PrivateAppState(
    val activeFolderUri: String? = null,
    val preferences: EditorPreferences = EditorPreferences(),
    val sessionsByFolder: Map<String, FolderSessionCache> = emptyMap(),
    val importedPalettes: List<ColorPalette> = emptyList(),
    val selectedPaletteId: String? = null
)

// Almacena exclusivamente metadatos privados de la app en context.filesDir:
// carpeta vinculada, preferencias del editor/visor/motor C++, paletas importadas y sesión por carpeta.
// Nunca guarda contenido SVG ni el historial Undo/Redo en disco.
class PrivateSessionStore(context: Context) {

    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, STATE_FILE_NAME)
    private val legacyPrefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    private val fileLock = Any()

    fun load(): PrivateAppState = synchronized(fileLock) {
        if (!stateFile.exists()) {
            // Migración única de la URI de carpeta si provenía de SharedPreferences previas.
            val legacyUri = legacyPrefs.getString(LEGACY_KEY_TREE_URI, null)
            return PrivateAppState(activeFolderUri = legacyUri)
        }

        return runCatching {
            val raw = stateFile.readText(Charsets.UTF_8)
            parseState(JSONObject(raw))
        }.getOrElse {
            PrivateAppState()
        }
    }

    // Escritura atómica mediante archivo temporal + reemplazo para evitar JSON corrupto ante cierres abruptos.
    fun save(state: PrivateAppState) = synchronized(fileLock) {
        runCatching {
            val json = serializeState(state).toString()
            val tmpFile = File(appContext.filesDir, "$STATE_FILE_NAME.tmp")
            tmpFile.writeText(json, Charsets.UTF_8)
            if (stateFile.exists()) {
                stateFile.delete()
            }
            if (!tmpFile.renameTo(stateFile)) {
                stateFile.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private fun parseState(root: JSONObject): PrivateAppState {
        val activeFolder = root.optString("activeFolderUri", "").ifBlank { null }

        val prefsObj = root.optJSONObject("preferences")
        val preferences = if (prefsObj != null) {
            val rawGridStep = prefsObj.optDouble("gridStep", 8.0)
            val safeGridStep = clampGridStep(rawGridStep)
            val rawTabWidth = prefsObj.optInt("tabWidth", 2)
            val safeTabWidth = if (rawTabWidth == 4) 4 else 2
            val rawAutosaveMs = prefsObj.optLong("autosaveIntervalMs", 500L)
            val safeAutosaveMs = if (rawAutosaveMs in ALLOWED_AUTOSAVE_MS) rawAutosaveMs else 500L
            val rawDebounceMs = prefsObj.optLong("renderDebounceMs", 100L)
            val safeDebounceMs = if (rawDebounceMs in ALLOWED_DEBOUNCE_MS) rawDebounceMs else 100L

            EditorPreferences(
                canvasBgId = prefsObj.optString("canvasBgId", CanvasBackground.DARK.id),
                showGrid = prefsObj.optBoolean("showGrid", false),
                gridStep = safeGridStep,
                gridOpacity = clampGridOpacity(prefsObj.optDouble("gridOpacity", 0.14)),
                gridStrokeWidth = clampGridStrokeWidth(prefsObj.optDouble("gridStrokeWidth", 0.5)),
                showCoordsCursor = prefsObj.optBoolean("showCoordsCursor", true),
                showCenterAxes = prefsObj.optBoolean("showCenterAxes", true),
                showSymmetryGuides = prefsObj.optBoolean("showSymmetryGuides", false),
                previewFraction = prefsObj.optDouble("previewFraction", 0.40)
                    .toFloat()
                    .coerceIn(0.18f, 0.70f),
                fontSizeSp = prefsObj.optInt("fontSizeSp", 13).coerceIn(11, 18),
                tabWidth = safeTabWidth,
                wordWrap = prefsObj.optBoolean("wordWrap", false),
                showLineNumbers = prefsObj.optBoolean("showLineNumbers", true),
                autosaveEnabled = prefsObj.optBoolean("autosaveEnabled", true),
                autosaveIntervalMs = safeAutosaveMs,
                renderDebounceMs = safeDebounceMs,
                useNativeCppEngine = prefsObj.optBoolean("useNativeCppEngine", true)
            )
        } else {
            EditorPreferences()
        }

        val sessionsObj = root.optJSONObject("sessionsByFolder")
        val sessionsMap = LinkedHashMap<String, FolderSessionCache>()
        if (sessionsObj != null) {
            val keys = sessionsObj.keys()
            while (keys.hasNext()) {
                val folderKey = keys.next()
                val sessionJson = sessionsObj.optJSONObject(folderKey) ?: continue
                val tabsArray = sessionJson.optJSONArray("openTabs")
                val openTabs = ArrayList<CachedTabState>(tabsArray?.length() ?: 0)
                if (tabsArray != null) {
                    for (i in 0 until tabsArray.length()) {
                        val tabObj = tabsArray.optJSONObject(i) ?: continue
                        val uriStr = tabObj.optString("uriString", "")
                        if (uriStr.isBlank()) continue
                        val foldsArr = tabObj.optJSONArray("foldedLines")
                        val folded = LinkedHashSet<Int>()
                        if (foldsArr != null) {
                            for (j in 0 until foldsArr.length()) {
                                val line = foldsArr.optInt(j, -1)
                                if (line > 0) folded.add(line)
                            }
                        }
                        openTabs.add(CachedTabState(uriString = uriStr, foldedLines = folded))
                    }
                }
                val expandedArr = sessionJson.optJSONArray("expandedFolderUris")
                val expanded = LinkedHashSet<String>()
                if (expandedArr != null) {
                    for (k in 0 until expandedArr.length()) {
                        val u = expandedArr.optString(k, "")
                        if (u.isNotBlank()) expanded.add(u)
                    }
                }
                val activeFileUri = sessionJson.optString("activeFileUri", "").ifBlank { null }
                sessionsMap[folderKey] = FolderSessionCache(
                    openTabs = openTabs,
                    activeFileUri = activeFileUri,
                    expandedFolderUris = expanded
                )
            }
        }

        val palettesArr = root.optJSONArray("importedPalettes")
        val importedPalettes = ArrayList<ColorPalette>(palettesArr?.length() ?: 0)
        if (palettesArr != null) {
            for (i in 0 until palettesArr.length()) {
                val pObj = palettesArr.optJSONObject(i) ?: continue
                val pId = pObj.optString("id", "").trim()
                val pName = pObj.optString("name", "").trim()
                val pFmt = pObj.optString("formatLabel", "PAL").trim().ifEmpty { "PAL" }
                val colorsArr = pObj.optJSONArray("colors") ?: continue
                val colors = ArrayList<String>(colorsArr.length())
                for (j in 0 until colorsArr.length()) {
                    val rawHex = colorsArr.optString(j, "")
                    val norm = SvgColorUtils.normalizeToRgbaHex(rawHex) ?: continue
                    colors.add(SvgColorUtils.toCompactDisplayHex(norm))
                }
                if (pId.isNotEmpty() && pName.isNotEmpty()) {
                    importedPalettes.add(
                        ColorPalette(
                            id = pId,
                            name = pName,
                            formatLabel = pFmt,
                            source = "imported",
                            colors = colors.distinctBy { it.lowercase() }
                        )
                    )
                }
            }
        }
        val selectedPaletteId = root.optString("selectedPaletteId", "").ifBlank { null }

        return PrivateAppState(
            activeFolderUri = activeFolder,
            preferences = preferences,
            sessionsByFolder = sessionsMap,
            importedPalettes = importedPalettes,
            selectedPaletteId = selectedPaletteId
        )
    }

    private fun serializeState(state: PrivateAppState): JSONObject {
        val root = JSONObject()
        if (state.activeFolderUri != null) {
            root.put("activeFolderUri", state.activeFolderUri)
        }

        val p = state.preferences
        val prefsObj = JSONObject().apply {
            put("canvasBgId", p.canvasBgId)
            put("showGrid", p.showGrid)
            put("gridStep", p.gridStep)
            put("gridOpacity", p.gridOpacity)
            put("gridStrokeWidth", p.gridStrokeWidth)
            put("showCoordsCursor", p.showCoordsCursor)
            put("showCenterAxes", p.showCenterAxes)
            put("showSymmetryGuides", p.showSymmetryGuides)
            put("previewFraction", p.previewFraction.toDouble())
            put("fontSizeSp", p.fontSizeSp)
            put("tabWidth", p.tabWidth)
            put("wordWrap", p.wordWrap)
            put("showLineNumbers", p.showLineNumbers)
            put("autosaveEnabled", p.autosaveEnabled)
            put("autosaveIntervalMs", p.autosaveIntervalMs)
            put("renderDebounceMs", p.renderDebounceMs)
            put("useNativeCppEngine", p.useNativeCppEngine)
        }
        root.put("preferences", prefsObj)

        val sessionsObj = JSONObject()
        state.sessionsByFolder.forEach { (folderKey, session) ->
            val tabsArr = JSONArray()
            session.openTabs.forEach { tab ->
                val foldsArr = JSONArray()
                tab.foldedLines.sorted().forEach { foldsArr.put(it) }
                val tabObj = JSONObject().apply {
                    put("uriString", tab.uriString)
                    put("foldedLines", foldsArr)
                }
                tabsArr.put(tabObj)
            }
            val expandedArr = JSONArray()
            session.expandedFolderUris.sorted().forEach { expandedArr.put(it) }
            val sessionJson = JSONObject().apply {
                put("openTabs", tabsArr)
                put("expandedFolderUris", expandedArr)
                if (session.activeFileUri != null) {
                    put("activeFileUri", session.activeFileUri)
                }
            }
            sessionsObj.put(folderKey, sessionJson)
        }
        root.put("sessionsByFolder", sessionsObj)

        if (state.importedPalettes.isNotEmpty()) {
            val palettesArr = JSONArray()
            state.importedPalettes.forEach { pal ->
                val colorsArr = JSONArray()
                pal.colors.forEach { colorsArr.put(it) }
                palettesArr.put(
                    JSONObject().apply {
                        put("id", pal.id)
                        put("name", pal.name)
                        put("formatLabel", pal.formatLabel)
                        put("colors", colorsArr)
                    }
                )
            }
            root.put("importedPalettes", palettesArr)
        }
        if (state.selectedPaletteId != null) {
            root.put("selectedPaletteId", state.selectedPaletteId)
        }
        return root
    }

    companion object {
        private const val STATE_FILE_NAME = "svg_editor_private_state.json"
        private const val LEGACY_PREFS_NAME = "svg_ide_workspace"
        private const val LEGACY_KEY_TREE_URI = "persisted_tree_uri"
        const val MIN_GRID_STEP = 0.25
        const val MAX_GRID_STEP = 500.0
        const val MIN_GRID_OPACITY = 0.05
        const val MAX_GRID_OPACITY = 0.90
        const val MIN_GRID_STROKE = 0.25
        const val MAX_GRID_STROKE = 3.0
        private val ALLOWED_AUTOSAVE_MS = setOf(500L, 1000L, 2000L)
        private val ALLOWED_DEBOUNCE_MS = setOf(50L, 100L, 250L)

        fun clampGridStep(value: Double): Double {
            if (!value.isFinite() || value <= 0.0) return 8.0
            val rounded = kotlin.math.round(value * 100.0) / 100.0
            return rounded.coerceIn(MIN_GRID_STEP, MAX_GRID_STEP)
        }

        fun clampGridOpacity(value: Double): Double {
            if (!value.isFinite() || value <= 0.0) return 0.14
            val rounded = kotlin.math.round(value * 100.0) / 100.0
            return rounded.coerceIn(MIN_GRID_OPACITY, MAX_GRID_OPACITY)
        }

        fun clampGridStrokeWidth(value: Double): Double {
            if (!value.isFinite() || value <= 0.0) return 0.5
            val rounded = kotlin.math.round(value * 100.0) / 100.0
            return rounded.coerceIn(MIN_GRID_STROKE, MAX_GRID_STROKE)
        }

        fun formatGridStep(value: Double): String {
            val safe = clampGridStep(value)
            val asLong = safe.toLong()
            return if (kotlin.math.abs(safe - asLong.toDouble()) < 1e-6) {
                asLong.toString()
            } else {
                safe.toBigDecimal().stripTrailingZeros().toPlainString()
            }
        }

        fun formatGridStrokeWidth(value: Double): String {
            val safe = clampGridStrokeWidth(value)
            val asLong = safe.toLong()
            return if (kotlin.math.abs(safe - asLong.toDouble()) < 1e-6) {
                asLong.toString()
            } else {
                safe.toBigDecimal().stripTrailingZeros().toPlainString()
            }
        }
    }
}
