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
    val activeFileUri: String? = null
)

data class EditorPreferences(
    val canvasBgId: String = CanvasBackground.DARK.id,
    val showGrid: Boolean = false,
    val previewFraction: Float = 0.40f
)

data class PrivateAppState(
    val activeFolderUri: String? = null,
    val preferences: EditorPreferences = EditorPreferences(),
    val sessionsByFolder: Map<String, FolderSessionCache> = emptyMap()
)

// Almacena exclusivamente metadatos privados de la app en context.filesDir:
// carpeta vinculada, preferencias del visor y pestañas abiertas indexadas por folderKey.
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
            EditorPreferences(
                canvasBgId = prefsObj.optString("canvasBgId", CanvasBackground.DARK.id),
                showGrid = prefsObj.optBoolean("showGrid", false),
                previewFraction = prefsObj.optDouble("previewFraction", 0.40)
                    .toFloat()
                    .coerceIn(0.18f, 0.70f)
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
                val activeFileUri = sessionJson.optString("activeFileUri", "").ifBlank { null }
                sessionsMap[folderKey] = FolderSessionCache(
                    openTabs = openTabs,
                    activeFileUri = activeFileUri
                )
            }
        }

        return PrivateAppState(
            activeFolderUri = activeFolder,
            preferences = preferences,
            sessionsByFolder = sessionsMap
        )
    }

    private fun serializeState(state: PrivateAppState): JSONObject {
        val root = JSONObject()
        if (state.activeFolderUri != null) {
            root.put("activeFolderUri", state.activeFolderUri)
        }

        val prefsObj = JSONObject().apply {
            put("canvasBgId", state.preferences.canvasBgId)
            put("showGrid", state.preferences.showGrid)
            put("previewFraction", state.preferences.previewFraction.toDouble())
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
            val sessionJson = JSONObject().apply {
                put("openTabs", tabsArr)
                if (session.activeFileUri != null) {
                    put("activeFileUri", session.activeFileUri)
                }
            }
            sessionsObj.put(folderKey, sessionJson)
        }
        root.put("sessionsByFolder", sessionsObj)
        return root
    }

    companion object {
        private const val STATE_FILE_NAME = "svg_editor_private_state.json"
        private const val LEGACY_PREFS_NAME = "svg_ide_workspace"
        private const val LEGACY_KEY_TREE_URI = "persisted_tree_uri"
    }
}
