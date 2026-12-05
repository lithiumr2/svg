package com.lithiumr2.svgeditor.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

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

data class WorkspaceTreeSnapshot(
    val rootUri: Uri,
    val folders: List<WorkspaceFolderNode>,
    val files: List<WorkspaceSvgFile>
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

    // Recorre recursivamente subcarpetas y .svg dentro del árbol SAF protegiendo contra ciclos.
    // Devuelve null si la carpeta raíz desapareció o perdió permisos.
    fun scanWorkspaceTree(treeUri: Uri): WorkspaceTreeSnapshot? {
        if (!isFolderAccessible(treeUri)) return null

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val folders = ArrayList<WorkspaceFolderNode>()
        val files = ArrayList<WorkspaceSvgFile>()
        val visitedIds = HashSet<String>()

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        fun scanDirectory(
            parentDocId: String,
            parentDocUri: Uri,
            parentRelPath: String,
            depth: Int
        ): Boolean {
            if (!visitedIds.add(parentDocId)) return true
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            val childFolders = ArrayList<Pair<String, WorkspaceFolderNode>>()
            val childFiles = ArrayList<WorkspaceSvgFile>()

            val queryOk = runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        val size = cursor.getLong(sizeIdx)
                        val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            cursor.getLong(modIdx)
                        } else {
                            0L
                        }
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val relPath = if (parentRelPath.isEmpty()) name else "$parentRelPath/$name"

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            childFolders.add(
                                docId to WorkspaceFolderNode(
                                    documentUri = docUri,
                                    parentUri = parentDocUri,
                                    name = name,
                                    relativePath = relPath,
                                    depth = depth
                                )
                            )
                        } else if (name.endsWith(".svg", ignoreCase = true)) {
                            childFiles.add(
                                WorkspaceSvgFile(
                                    documentUri = docUri,
                                    parentUri = parentDocUri,
                                    name = name,
                                    relativePath = relPath,
                                    sizeBytes = size,
                                    lastModified = modified,
                                    depth = depth
                                )
                            )
                        }
                    }
                } != null
            }.getOrDefault(false)

            if (!queryOk && depth == 0) return false

            childFolders.sortBy { it.second.name.lowercase() }
            childFiles.sortBy { it.name.lowercase() }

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
            return true
        }

        val ok = scanDirectory(rootDocId, rootDocUri, "", 0)
        return if (ok) {
            WorkspaceTreeSnapshot(rootUri = rootDocUri, folders = folders, files = files)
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
            val trimmed = preferredName.trim().replace('/', '_')
            val normalized = if (trimmed.endsWith(".svg", ignoreCase = true)) trimmed else "$trimmed.svg"
            if (normalized == ".svg") return null
            deduplicateFileName(normalized, existingInParent)
        } else {
            var idx = 1
            while (existingInParent.contains("svg_$idx.svg")) {
                idx++
            }
            "svg_$idx.svg"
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
}
