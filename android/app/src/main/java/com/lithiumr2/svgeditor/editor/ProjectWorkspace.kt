package com.lithiumr2.svgeditor.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream

data class WorkspaceFolderNode(
    val documentUri: Uri,
    val parentUri: Uri?,
    val name: String,
    val relativePath: String,
    val depth: Int
)

data class WorkspaceSvgFile(
    val documentUri: Uri,
    val parentUri: Uri,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val depth: Int
)

data class WorkspacePaletteFile(
    val documentUri: Uri,
    val parentUri: Uri,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModified: Long
)

data class WorkspaceTreeSnapshot(
    val rootUri: Uri,
    val folders: List<WorkspaceFolderNode>,
    val files: List<WorkspaceSvgFile>,
    val palettes: List<WorkspacePaletteFile> = emptyList()
)

// Gestiona el árbol jerárquico de carpetas y archivos .svg dentro de SAF (OpenDocumentTree).
// Usa consultas directas a DocumentsContract en segundo plano para recorrer subcarpetas con bajo costo IPC.
class ProjectWorkspace(private val context: Context) {

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    // Verifica que el permiso SAF siga vigente y que la carpeta raíz continúe existiendo.
    fun isFolderAccessible(treeUri: Uri): Boolean {
        val hasPerm = context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPerm) return false

        val folderDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        return folderDoc != null && folderDoc.exists() && folderDoc.isDirectory && folderDoc.canRead()
    }

    fun getRootDocumentUri(treeUri: Uri): Uri {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    }

    fun queryFolderName(treeUri: Uri): String {
        val folderDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val docName = folderDoc?.name
        if (!docName.isNullOrBlank()) return docName

        val docUri = getRootDocumentUri(treeUri)
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Carpeta"
    }

    // Decodifica la ruta legible del árbol SAF (p. ej. "primary:Documents/GodotProjects/td/Sprites/svg")
    // para que el usuario distinga carpetas con el mismo nombre en distintas ubicaciones.
    fun describeTreePath(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: treeUri.lastPathSegment
            ?: return queryFolderName(treeUri)
        val colonIdx = docId.indexOf(':')
        if (colonIdx == -1) return docId
        val volume = docId.substring(0, colonIdx)
        val rel = docId.substring(colonIdx + 1).trimStart('/')
        val volumeLabel = if (volume.equals("primary", ignoreCase = true)) {
            "Interno"
        } else {
            volume
        }
        return if (rel.isEmpty()) volumeLabel else "$volumeLabel/$rel"
    }

    // Recorre recursivamente subcarpetas, .svg y archivos de paleta dentro del árbol SAF protegiendo contra ciclos.
    // Incluye reintento para proveedores asíncronos (EXTRA_LOADING), respaldo sin proyección estricta
    // y lectura por DocumentFile para no omitir archivos en ningún proveedor SAF de Android.
    fun scanWorkspaceTree(treeUri: Uri): WorkspaceTreeSnapshot? {
        if (!isFolderAccessible(treeUri)) return null

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val folders = ArrayList<WorkspaceFolderNode>()
        val files = ArrayList<WorkspaceSvgFile>()
        val palettes = ArrayList<WorkspacePaletteFile>()
        val visitedDirIds = HashSet<String>()
        val seenFileUris = HashSet<String>()

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        data class RawChildEntry(
            val docId: String,
            val docUri: Uri,
            val name: String,
            val mime: String,
            val isDirectory: Boolean,
            val sizeBytes: Long,
            val lastModified: Long
        )

        fun queryChildrenOnce(childrenUri: Uri, useProjection: Boolean): Pair<List<RawChildEntry>?, Boolean> {
            var isStillLoading = false
            val entries = runCatching {
                context.contentResolver.query(
                    childrenUri,
                    if (useProjection) projection else null,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    isStillLoading = runCatching {
                        cursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING, false) == true
                    }.getOrDefault(false)

                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    val rows = ArrayList<RawChildEntry>()
                    while (cursor.moveToNext()) {
                        runCatching {
                            val docId = if (idIdx >= 0 && !cursor.isNull(idIdx)) {
                                cursor.getString(idIdx)
                            } else {
                                null
                            } ?: return@runCatching

                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val rawName = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                                cursor.getString(nameIdx)
                            } else {
                                null
                            } ?: docId.substringAfterLast('/')

                            val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) {
                                cursor.getString(mimeIdx) ?: ""
                            } else {
                                ""
                            }
                            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                cursor.getLong(sizeIdx)
                            } else {
                                0L
                            }
                            val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                                cursor.getLong(modIdx)
                            } else {
                                0L
                            }
                            val isDir = mime.equals(DocumentsContract.Document.MIME_TYPE_DIR, ignoreCase = true)
                            rows.add(
                                RawChildEntry(
                                    docId = docId,
                                    docUri = docUri,
                                    name = rawName,
                                    mime = mime,
                                    isDirectory = isDir,
                                    sizeBytes = size,
                                    lastModified = modified
                                )
                            )
                        }
                    }
                    rows
                }
            }.getOrNull()
            return entries to isStillLoading
        }

        fun listChildrenResilient(parentDocId: String, parentDocUri: Uri): List<RawChildEntry>? {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            // Si el proveedor indica EXTRA_LOADING=true (p. ej. almacenes externos lentos), reintenta brevemente.
            for (attempt in 0 until 3) {
                val (rows, loading) = queryChildrenOnce(childrenUri, useProjection = true)
                if (rows != null) {
                    if (!loading || attempt == 2) return rows
                    runCatching { Thread.sleep(150L) }
                    continue
                }
                break
            }

            // Respaldo 1: consulta sin proyección estricta por si algún proveedor rechaza columnas opcionales.
            val (unprojectedRows, _) = queryChildrenOnce(childrenUri, useProjection = false)
            if (unprojectedRows != null) return unprojectedRows

            // Respaldo 2: DocumentFile.listFiles() usando el árbol SAF.
            val parentDoc = runCatching {
                DocumentFile.fromTreeUri(context, parentDocUri)
                    ?: DocumentFile.fromSingleUri(context, parentDocUri)
            }.getOrNull() ?: return null

            return runCatching {
                parentDoc.listFiles().mapNotNull { child ->
                    val name = child.name ?: return@mapNotNull null
                    val docId = runCatching { DocumentsContract.getDocumentId(child.uri) }.getOrNull()
                        ?: child.uri.toString()
                    RawChildEntry(
                        docId = docId,
                        docUri = child.uri,
                        name = name,
                        mime = child.type ?: "",
                        isDirectory = child.isDirectory,
                        sizeBytes = child.length(),
                        lastModified = child.lastModified()
                    )
                }
            }.getOrNull()
        }

        fun scanDirectory(
            parentDocId: String,
            parentDocUri: Uri,
            parentRelPath: String,
            depth: Int
        ): Boolean {
            if (!visitedDirIds.add(parentDocId)) return true
            val entries = listChildrenResilient(parentDocId, parentDocUri)
            if (entries == null) {
                return depth > 0
            }

            val childFolders = ArrayList<Pair<String, WorkspaceFolderNode>>()
            val childFiles = ArrayList<WorkspaceSvgFile>()
            val childPalettes = ArrayList<WorkspacePaletteFile>()

            for (entry in entries) {
                val cleanName = entry.name.trim()
                if (cleanName.isEmpty()) continue
                val relPath = if (parentRelPath.isEmpty()) cleanName else "$parentRelPath/$cleanName"

                if (entry.isDirectory) {
                    childFolders.add(
                        entry.docId to WorkspaceFolderNode(
                            documentUri = entry.docUri,
                            parentUri = parentDocUri,
                            name = cleanName,
                            relativePath = relPath,
                            depth = depth
                        )
                    )
                } else {
                    val isSvg = cleanName.endsWith(".svg", ignoreCase = true) ||
                        entry.mime.equals("image/svg+xml", ignoreCase = true)
                    if (isSvg && seenFileUris.add(entry.docUri.toString())) {
                        val normalizedName = if (cleanName.endsWith(".svg", ignoreCase = true)) {
                            cleanName
                        } else {
                            "$cleanName.svg"
                        }
                        val normalizedRel = if (parentRelPath.isEmpty()) {
                            normalizedName
                        } else {
                            "$parentRelPath/$normalizedName"
                        }
                        childFiles.add(
                            WorkspaceSvgFile(
                                documentUri = entry.docUri,
                                parentUri = parentDocUri,
                                name = normalizedName,
                                relativePath = normalizedRel,
                                sizeBytes = entry.sizeBytes,
                                lastModified = entry.lastModified,
                                depth = depth
                            )
                        )
                    } else if (!isSvg &&
                        SvgPaletteParser.isSupportedPaletteFileName(cleanName) &&
                        entry.sizeBytes <= MAX_PALETTE_BYTES &&
                        seenFileUris.add(entry.docUri.toString())
                    ) {
                        childPalettes.add(
                            WorkspacePaletteFile(
                                documentUri = entry.docUri,
                                parentUri = parentDocUri,
                                name = cleanName,
                                relativePath = relPath,
                                sizeBytes = entry.sizeBytes,
                                lastModified = entry.lastModified
                            )
                        )
                    }
                }
            }

            childFolders.sortBy { it.second.name.lowercase() }
            childFiles.sortBy { it.name.lowercase() }
            childPalettes.sortBy { it.name.lowercase() }

            for ((childDocId, folderNode) in childFolders) {
                folders.add(folderNode)
                scanDirectory(
                    parentDocId = childDocId,
                    parentDocUri = folderNode.documentUri,
                    parentRelPath = folderNode.relativePath,
                    depth = depth + 1
                )
            }
            files.addAll(childFiles)
            palettes.addAll(childPalettes)
            return true
        }

        val ok = scanDirectory(rootDocId, rootDocUri, "", 0)
        return if (ok) {
            WorkspaceTreeSnapshot(rootUri = rootDocUri, folders = folders, files = files, palettes = palettes)
        } else {
            null
        }
    }

    // Crea un archivo .svg en la raíz o en la subcarpeta destino indicada por targetParentUri.
    fun createUniqueSvgFile(
        treeUri: Uri,
        preferredName: String?,
        initialContent: String,
        targetParentUri: Uri? = null
    ): WorkspaceSvgFile? {
        if (!isFolderAccessible(treeUri)) return null
        val snapshot = scanWorkspaceTree(treeUri) ?: return null
        val parentUri = targetParentUri ?: snapshot.rootUri

        val existingInParent = snapshot.files
            .filter { it.parentUri == parentUri }
            .map { it.name.lowercase() }
            .toSet()

        val targetName = if (!preferredName.isNullOrBlank()) {
            val normalized = SvgTemplates.buildSvgFileName(preferredName)
            if (normalized.isEmpty()) return null
            deduplicateFileName(normalized, existingInParent)
        } else {
            "${SvgTemplates.suggestDefaultSvgStem(existingInParent)}.svg"
        }

        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                "image/svg+xml",
                targetName
            )
        }.getOrNull() ?: return null

        if (!writeText(createdUri, initialContent)) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
            return null
        }

        val parentFolder = snapshot.folders.firstOrNull { it.documentUri == parentUri }
        val relPath = if (parentFolder == null) targetName else "${parentFolder.relativePath}/$targetName"
        val depth = if (parentFolder == null) 0 else parentFolder.depth + 1
        return WorkspaceSvgFile(
            documentUri = createdUri,
            parentUri = parentUri,
            name = targetName,
            relativePath = relPath,
            sizeBytes = initialContent.toByteArray(Charsets.UTF_8).size.toLong(),
            lastModified = queryLastModified(createdUri),
            depth = depth
        )
    }

    // Crea una subcarpeta dentro de la raíz o de otra subcarpeta SAF existente.
    fun createSubfolder(
        treeUri: Uri,
        preferredName: String,
        parentDocUri: Uri? = null
    ): WorkspaceFolderNode? {
        if (!isFolderAccessible(treeUri)) return null
        val snapshot = scanWorkspaceTree(treeUri) ?: return null
        val targetParent = parentDocUri ?: snapshot.rootUri
        val cleanName = preferredName.trim().replace('/', '_')
        if (cleanName.isBlank()) return null

        val existingDirs = snapshot.folders
            .filter { it.parentUri == targetParent }
            .map { it.name.lowercase() }
            .toSet()
        val finalName = deduplicateFolderName(cleanName, existingDirs)

        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                targetParent,
                DocumentsContract.Document.MIME_TYPE_DIR,
                finalName
            )
        }.getOrNull() ?: return null

        val parentFolder = snapshot.folders.firstOrNull { it.documentUri == targetParent }
        val relPath = if (parentFolder == null) finalName else "${parentFolder.relativePath}/$finalName"
        val depth = if (parentFolder == null) 0 else parentFolder.depth + 1
        return WorkspaceFolderNode(
            documentUri = createdUri,
            parentUri = targetParent,
            name = finalName,
            relativePath = relPath,
            depth = depth
        )
    }

    // Renombra un archivo o subcarpeta en SAF. Algunos proveedores devuelven una URI nueva tras renombrar.
    fun renameDocument(
        targetUri: Uri,
        rawNewName: String,
        isDirectory: Boolean
    ): Uri? {
        val sanitized = rawNewName.trim().replace('/', '_')
        if (sanitized.isBlank()) return null
        val finalName = if (isDirectory || sanitized.endsWith(".svg", ignoreCase = true)) {
            sanitized
        } else {
            "$sanitized.svg"
        }
        return runCatching {
            DocumentsContract.renameDocument(context.contentResolver, targetUri, finalName)
        }.getOrNull()
    }

    // Duplica un .svg dentro de la misma carpeta añadiendo sufijo secuencial seguro.
    fun duplicateSvgFile(treeUri: Uri, sourceFile: WorkspaceSvgFile): WorkspaceSvgFile? {
        val content = readText(sourceFile.documentUri) ?: return null
        val stem = sourceFile.name.removeSuffix(".svg").removeSuffix(".SVG")
        return createUniqueSvgFile(
            treeUri = treeUri,
            preferredName = "${stem}_copia.svg",
            initialContent = content,
            targetParentUri = sourceFile.parentUri
        )
    }

    // Mueve un .svg o subcarpeta hacia otra carpeta destino.
    // Intenta movimiento nativo SAF y, si el proveedor no lo soporta en archivos, realiza copia + borrado atómico.
    fun moveDocument(
        treeUri: Uri,
        sourceUri: Uri,
        sourceParentUri: Uri,
        targetParentUri: Uri,
        displayName: String,
        isDirectory: Boolean
    ): Uri? {
        if (sourceParentUri == targetParentUri || sourceUri == targetParentUri) return null

        val nativeMoved = runCatching {
            DocumentsContract.moveDocument(
                context.contentResolver,
                sourceUri,
                sourceParentUri,
                targetParentUri
            )
        }.getOrNull()
        if (nativeMoved != null) return nativeMoved

        if (isDirectory) return null

        val content = readText(sourceUri) ?: return null
        val created = createUniqueSvgFile(
            treeUri = treeUri,
            preferredName = displayName,
            initialContent = content,
            targetParentUri = targetParentUri
        ) ?: return null

        deleteDocument(sourceUri)
        return created.documentUri
    }

    fun deleteDocument(targetUri: Uri): Boolean {
        val deletedViaContract = runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, targetUri)
        }.getOrDefault(false)
        if (deletedViaContract) return true

        return runCatching {
            DocumentFile.fromSingleUri(context, targetUri)?.delete() ?: false
        }.getOrDefault(false)
    }

    fun isDocumentReadable(uri: Uri): Boolean {
        val doc = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
        return doc != null && doc.exists() && doc.canRead()
    }

    fun queryLastModified(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    fun readBytes(uri: Uri, maxBytes: Int = MAX_PALETTE_BYTES.toInt()): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    val remaining = maxBytes - total
                    if (remaining <= 0) break
                    val toWrite = minOf(read, remaining)
                    out.write(buf, 0, toWrite)
                    total += toWrite
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    fun queryDisplayName(uri: Uri): String? {
        val fromCursor = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (fromCursor != null) return fromCursor

        val fromDoc = runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (fromDoc != null) return fromDoc

        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
    }

    // Crea o actualiza un archivo .pallete en la raíz de la carpeta vinculada por SAF.
    fun createOrUpdatePaletteFile(
        treeUri: Uri,
        preferredStem: String,
        content: String
    ): WorkspacePaletteFile? {
        if (!isFolderAccessible(treeUri)) return null
        val snapshot = scanWorkspaceTree(treeUri) ?: return null
        val cleanStem = preferredStem.trim()
            .removeSuffix(".pallete")
            .removeSuffix(".palette")
            .replace('/', '_')
            .ifBlank { "paleta_proyecto" }
        val fileName = "$cleanStem.pallete"

        val existing = snapshot.palettes.firstOrNull {
            it.parentUri == snapshot.rootUri && it.name.equals(fileName, ignoreCase = true)
        }
        if (existing != null) {
            if (!writeText(existing.documentUri, content)) return null
            return existing.copy(
                sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
                lastModified = queryLastModified(existing.documentUri)
            )
        }

        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                snapshot.rootUri,
                "text/plain",
                fileName
            )
        }.getOrNull() ?: return null

        if (!writeText(createdUri, content)) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
            return null
        }

        return WorkspacePaletteFile(
            documentUri = createdUri,
            parentUri = snapshot.rootUri,
            name = fileName,
            relativePath = fileName,
            sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
            lastModified = queryLastModified(createdUri)
        )
    }

    fun readText(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
        }.getOrNull()
    }

    // Trunca y escribe el contenido actualizado directamente sobre el archivo SAF existente.
    fun writeText(uri: Uri, content: String): Boolean {
        val modes = listOf("wt", "rwt")
        for (mode in modes) {
            val wrote = runCatching {
                val stream = context.contentResolver.openOutputStream(uri, mode) ?: return@runCatching false
                stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(content)
                    writer.flush()
                }
                true
            }.getOrDefault(false)
            if (wrote) return true
        }
        return false
    }

    private fun deduplicateFileName(baseWithExt: String, existingLower: Set<String>): String {
        if (!existingLower.contains(baseWithExt.lowercase())) return baseWithExt
        val stem = baseWithExt.substringBeforeLast('.')
        var n = 2
        while (existingLower.contains("${stem}_$n.svg".lowercase())) {
            n++
        }
        return "${stem}_$n.svg"
    }

    private fun deduplicateFolderName(baseName: String, existingLower: Set<String>): String {
        if (!existingLower.contains(baseName.lowercase())) return baseName
        var n = 2
        while (existingLower.contains("${baseName}_$n".lowercase())) {
            n++
        }
        return "${baseName}_$n"
    }

    companion object {
        private const val MAX_PALETTE_BYTES = 512L * 1024L
    }
}
