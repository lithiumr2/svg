package com.lithiumr2.svgeditor.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.ColorPalette
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.editor.WorkspaceFolderNode
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

private sealed interface TreeRowItem {
    val key: String

    data class FolderRow(
        val folder: WorkspaceFolderNode,
        val isExpanded: Boolean
    ) : TreeRowItem {
        override val key: String = "dir:${folder.documentUri}"
    }

    data class FileRow(
        val file: WorkspaceSvgFile
    ) : TreeRowItem {
        override val key: String = "file:${file.documentUri}"
    }
}

private sealed interface DrawerModalState {
    data class CreateFolder(val targetParentUri: Uri?, val targetLabel: String) : DrawerModalState
    data class RenameItem(
        val targetUri: Uri,
        val currentName: String,
        val isDirectory: Boolean
    ) : DrawerModalState
    data class MoveItem(
        val sourceUri: Uri,
        val sourceParentUri: Uri,
        val displayName: String,
        val relativePath: String,
        val isDirectory: Boolean
    ) : DrawerModalState
    data class ConfirmDelete(
        val targetUri: Uri,
        val displayName: String,
        val isDirectory: Boolean
    ) : DrawerModalState
}

// Cajón jerárquico de la carpeta vinculada por SAF: muestra árbol de subcarpetas expandibles,
// buscador rápido por nombre/ruta y menú contextual (⋮) para crear, renombrar, duplicar, mover o eliminar.
@Composable
fun ProjectDrawerContent(
    folderName: String?,
    folderPath: String?,
    rootUri: Uri?,
    folders: List<WorkspaceFolderNode>,
    files: List<WorkspaceSvgFile>,
    expandedFolderUris: Set<String>,
    activeUriString: String?,
    onToggleFolderExpanded: (String) -> Unit,
    onSetExpandedFolders: (Set<String>) -> Unit,
    onSelectFolder: () -> Unit,
    onRefreshFolder: () -> Unit,
    onRequestCreateSvg: (targetParentUri: Uri?, targetLabel: String) -> Unit,
    onCreateSubfolder: (name: String, parentUri: Uri?) -> Unit,
    onOpenWorkspaceFile: (WorkspaceSvgFile) -> Unit,
    onRenameItem: (targetUri: Uri, newName: String, isDirectory: Boolean) -> Unit,
    onDuplicateFile: (WorkspaceSvgFile) -> Unit,
    onMoveItem: (
        sourceUri: Uri,
        sourceParentUri: Uri,
        targetParentUri: Uri,
        displayName: String,
        isDirectory: Boolean
    ) -> Unit,
    onDeleteItem: (targetUri: Uri, isDirectory: Boolean) -> Unit,
    palettes: List<ColorPalette> = emptyList(),
    selectedPaletteId: String? = null,
    onSelectPalette: (ColorPalette) -> Unit = {},
    onImportPalette: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var modalState by remember { mutableStateOf<DrawerModalState?>(null) }
    var palettesExpanded by remember { mutableStateOf(false) }

    val visibleRows = remember(rootUri, folders, files, expandedFolderUris, searchQuery) {
        if (rootUri == null) {
            emptyList()
        } else {
            buildVisibleTreeRows(
                rootUri = rootUri,
                folders = folders,
                files = files,
                expandedFolderUris = expandedFolderUris,
                query = searchQuery.trim()
            )
        }
    }

    Column(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(GrayPalette.BgSurface)
            .systemBarsPadding()
    ) {
        val folderSvgCounts = remember(folders, files) {
            val counts = HashMap<String, Int>()
            files.forEach { file ->
                var rel = file.relativePath.substringBeforeLast('/', "")
                while (rel.isNotEmpty()) {
                    counts[rel] = (counts[rel] ?: 0) + 1
                    rel = rel.substringBeforeLast('/', "")
                }
            }
            counts
        }
        val allExpanded = folders.isNotEmpty() && folders.all {
            expandedFolderUris.contains(it.documentUri.toString())
        }

        // Cabecera de carpeta raíz con ruta completa y conteo real de archivos .svg detectados
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderName ?: "Carpeta",
                    color = GrayPalette.TextBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!folderPath.isNullOrBlank()) {
                    Text(
                        text = folderPath,
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${files.size} .svg" + if (folders.isNotEmpty()) " · ${folders.size} carpetas" else "",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (folders.isNotEmpty()) {
                Text(
                    text = if (allExpanded) "Colapsar" else "Expandir",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .clickable {
                            if (allExpanded) {
                                onSetExpandedFolders(emptySet())
                            } else {
                                onSetExpandedFolders(folders.map { it.documentUri.toString() }.toSet())
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
            if (folderName != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onRefreshFolder),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = EditorIcons.Refresh,
                        contentDescription = "Recargar árbol",
                        tint = GrayPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        // Acciones rápidas en raíz: + SVG, + Carpeta, Cambiar carpeta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DrawerActionButton(
                label = "+ .svg",
                modifier = Modifier.weight(1f),
                onClick = {
                    onRequestCreateSvg(rootUri, folderName ?: "Raíz")
                }
            )
            DrawerActionButton(
                label = "+ Carpeta",
                modifier = Modifier.weight(1f),
                onClick = {
                    modalState = DrawerModalState.CreateFolder(
                        targetParentUri = rootUri,
                        targetLabel = folderName ?: "Raíz"
                    )
                }
            )
            DrawerActionButton(
                label = "Cambiar",
                modifier = Modifier.weight(1f),
                onClick = onSelectFolder
            )
        }
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        // Filtro rápido por nombre o subcarpeta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgSurface, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = EditorIcons.Search,
                    contentDescription = null,
                    tint = GrayPalette.TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Filtrar .svg o subcarpeta…",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = GrayPalette.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp
                        ),
                        cursorBrush = SolidColor(GrayPalette.TextBright),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Text(
                        text = "×",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { searchQuery = "" }
                            .padding(horizontal = 4.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        if (visibleRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "Sin coincidencias para \"$searchQuery\""
                    } else {
                        "Sin archivos .svg en esta carpeta"
                    },
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(visibleRows, key = { it.key }) { row ->
                    when (row) {
                        is TreeRowItem.FolderRow -> FolderTreeRow(
                            folder = row.folder,
                            svgCount = folderSvgCounts[row.folder.relativePath] ?: 0,
                            isExpanded = row.isExpanded,
                            onToggle = { onToggleFolderExpanded(row.folder.documentUri.toString()) },
                            onNewFileHere = {
                                onRequestCreateSvg(
                                    row.folder.documentUri,
                                    row.folder.relativePath
                                )
                            },
                            onNewSubfolderHere = {
                                modalState = DrawerModalState.CreateFolder(
                                    targetParentUri = row.folder.documentUri,
                                    targetLabel = row.folder.relativePath
                                )
                            },
                            onRename = {
                                modalState = DrawerModalState.RenameItem(
                                    targetUri = row.folder.documentUri,
                                    currentName = row.folder.name,
                                    isDirectory = true
                                )
                            },
                            onMove = {
                                val parentUri = row.folder.parentUri ?: rootUri ?: return@FolderTreeRow
                                modalState = DrawerModalState.MoveItem(
                                    sourceUri = row.folder.documentUri,
                                    sourceParentUri = parentUri,
                                    displayName = row.folder.name,
                                    relativePath = row.folder.relativePath,
                                    isDirectory = true
                                )
                            },
                            onDelete = {
                                modalState = DrawerModalState.ConfirmDelete(
                                    targetUri = row.folder.documentUri,
                                    displayName = row.folder.relativePath,
                                    isDirectory = true
                                )
                            }
                        )

                        is TreeRowItem.FileRow -> FileTreeRow(
                            file = row.file,
                            isActive = row.file.documentUri.toString() == activeUriString,
                            onOpen = { onOpenWorkspaceFile(row.file) },
                            onRename = {
                                modalState = DrawerModalState.RenameItem(
                                    targetUri = row.file.documentUri,
                                    currentName = row.file.name,
                                    isDirectory = false
                                )
                            },
                            onDuplicate = { onDuplicateFile(row.file) },
                            onMove = {
                                modalState = DrawerModalState.MoveItem(
                                    sourceUri = row.file.documentUri,
                                    sourceParentUri = row.file.parentUri,
                                    displayName = row.file.name,
                                    relativePath = row.file.relativePath,
                                    isDirectory = false
                                )
                            },
                            onDelete = {
                                modalState = DrawerModalState.ConfirmDelete(
                                    targetUri = row.file.documentUri,
                                    displayName = row.file.relativePath,
                                    isDirectory = false
                                )
                            }
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                }
            }
        }

        // Sección compacta de paletas detectadas en carpeta o importadas
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .clickable { palettesExpanded = !palettesExpanded }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (palettesExpanded) EditorIcons.ChevronDown else EditorIcons.ChevronRight,
                    contentDescription = null,
                    tint = GrayPalette.TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Paletas (${palettes.size})",
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .clickable(onClick = onImportPalette)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "+ Importar",
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }

        if (palettesExpanded) {
            if (palettes.isEmpty()) {
                Text(
                    text = "Soporta .pallete, .gpl, .pal, .hex, .tres, .aco, .ase, .json, .css",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 152.dp)
                        .verticalScroll(rememberScrollState())
                        .background(GrayPalette.BgSurface)
                ) {
                    palettes.forEach { pal ->
                        val isSelected = pal.id == selectedPaletteId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) GrayPalette.BgHover else GrayPalette.BgSurface)
                                .clickable { onSelectPalette(pal) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pal.name,
                                    color = if (isSelected) GrayPalette.TextBright else GrayPalette.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pal.formatLabel} · ${pal.colors.size} colores",
                                    color = GrayPalette.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    maxLines = 1
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                pal.colors.take(5).forEach { hex ->
                                    val c = SvgColorUtils.parseComposeColor(hex) ?: return@forEach
                                    CheckerSwatch(color = c, modifier = Modifier.size(11.dp))
                                }
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                    }
                }
            }
        }
    }

    when (val modal = modalState) {
        is DrawerModalState.CreateFolder -> {
            NamePromptDialog(
                title = "Nueva subcarpeta",
                subtitle = "Dentro de: ${modal.targetLabel}",
                initialValue = "iconos",
                confirmLabel = "Crear",
                onConfirm = { name ->
                    onCreateSubfolder(name, modal.targetParentUri)
                    modalState = null
                },
                onDismiss = { modalState = null }
            )
        }

        is DrawerModalState.RenameItem -> {
            NamePromptDialog(
                title = if (modal.isDirectory) "Renombrar carpeta" else "Renombrar archivo",
                subtitle = "Nombre actual: ${modal.currentName}",
                initialValue = modal.currentName,
                confirmLabel = "Renombrar",
                onConfirm = { name ->
                    onRenameItem(modal.targetUri, name, modal.isDirectory)
                    modalState = null
                },
                onDismiss = { modalState = null }
            )
        }

        is DrawerModalState.MoveItem -> {
            if (rootUri != null) {
                MoveTargetDialog(
                    itemName = modal.displayName,
                    sourceUri = modal.sourceUri,
                    sourceParentUri = modal.sourceParentUri,
                    sourceRelPath = modal.relativePath,
                    isDirectory = modal.isDirectory,
                    rootUri = rootUri,
                    rootName = folderName ?: "Raíz",
                    folders = folders,
                    onPickDestination = { targetParentUri ->
                        onMoveItem(
                            modal.sourceUri,
                            modal.sourceParentUri,
                            targetParentUri,
                            modal.displayName,
                            modal.isDirectory
                        )
                        modalState = null
                    },
                    onDismiss = { modalState = null }
                )
            }
        }

        is DrawerModalState.ConfirmDelete -> {
            ConfirmDeleteDialog(
                displayName = modal.displayName,
                isDirectory = modal.isDirectory,
                onConfirm = {
                    onDeleteItem(modal.targetUri, modal.isDirectory)
                    modalState = null
                },
                onDismiss = { modalState = null }
            )
        }

        null -> Unit
    }
}

@Composable
private fun FolderTreeRow(
    folder: WorkspaceFolderNode,
    svgCount: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onNewFileHere: () -> Unit,
    onNewSubfolderHere: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot.copy(alpha = 0.6f))
            .clickable(onClick = onToggle)
            .padding(
                start = (8 + folder.depth * 14).dp,
                end = 4.dp,
                top = 6.dp,
                bottom = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isExpanded) EditorIcons.ChevronDown else EditorIcons.ChevronRight,
            contentDescription = null,
            tint = GrayPalette.TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = EditorIcons.FolderNode,
            contentDescription = null,
            tint = GrayPalette.TextPrimary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = folder.name,
            color = GrayPalette.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (svgCount > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$svgCount",
                color = GrayPalette.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
        Box {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = EditorIcons.MoreVert,
                    contentDescription = "Acciones de carpeta",
                    tint = GrayPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            GrayDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                GrayMenuItem("Nuevo .svg aquí") { menuOpen = false; onNewFileHere() }
                GrayMenuItem("Nueva subcarpeta") { menuOpen = false; onNewSubfolderHere() }
                GrayMenuItem("Renombrar") { menuOpen = false; onRename() }
                GrayMenuItem("Mover a…") { menuOpen = false; onMove() }
                GrayMenuItem("Eliminar") { menuOpen = false; onDelete() }
            }
        }
    }
}

@Composable
private fun FileTreeRow(
    file: WorkspaceSvgFile,
    isActive: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isActive) GrayPalette.BgHover else GrayPalette.BgSurface)
            .clickable(onClick = onOpen)
            .padding(
                start = (24 + file.depth * 14).dp,
                end = 4.dp,
                top = 6.dp,
                bottom = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = file.name,
            color = if (isActive) GrayPalette.TextBright else GrayPalette.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = formatCompactSize(file.sizeBytes),
            color = GrayPalette.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
        Box {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = EditorIcons.MoreVert,
                    contentDescription = "Acciones de archivo",
                    tint = GrayPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            GrayDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                GrayMenuItem("Abrir") { menuOpen = false; onOpen() }
                GrayMenuItem("Renombrar") { menuOpen = false; onRename() }
                GrayMenuItem("Duplicar") { menuOpen = false; onDuplicate() }
                GrayMenuItem("Mover a…") { menuOpen = false; onMove() }
                GrayMenuItem("Eliminar") { menuOpen = false; onDelete() }
            }
        }
    }
}

@Composable
private fun GrayDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .background(GrayPalette.BgElevated)
            .border(1.dp, GrayPalette.Border)
    ) {
        content()
    }
}

@Composable
private fun GrayMenuItem(
    label: String,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = GrayPalette.TextPrimary,
                fontSize = 12.sp
            )
        },
        onClick = onClick
    )
}

@Composable
private fun NamePromptDialog(
    title: String,
    subtitle: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = GrayPalette.TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = GrayPalette.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = GrayPalette.TextBright,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp
                ),
                cursorBrush = SolidColor(GrayPalette.TextBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DialogButton(
                    label = "Cancelar",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss
                )
                DialogButton(
                    label = confirmLabel,
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val trimmed = value.trim()
                        if (trimmed.isNotEmpty()) onConfirm(trimmed)
                    }
                )
            }
        }
    }
}

@Composable
private fun MoveTargetDialog(
    itemName: String,
    sourceUri: Uri,
    sourceParentUri: Uri,
    sourceRelPath: String,
    isDirectory: Boolean,
    rootUri: Uri,
    rootName: String,
    folders: List<WorkspaceFolderNode>,
    onPickDestination: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val destinations = remember(folders, sourceUri, sourceParentUri, sourceRelPath, isDirectory, rootUri) {
        val list = ArrayList<Pair<Uri, String>>()
        if (sourceParentUri != rootUri) {
            list.add(rootUri to "/ (Raíz · $rootName)")
        }
        folders.forEach { folder ->
            val sameFolder = folder.documentUri == sourceUri || folder.documentUri == sourceParentUri
            val isChildOfSource = isDirectory && folder.relativePath.startsWith("$sourceRelPath/")
            if (!sameFolder && !isChildOfSource) {
                list.add(folder.documentUri to folder.relativePath)
            }
        }
        list
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Mover «$itemName»",
                color = GrayPalette.TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (destinations.isEmpty()) {
                Text(
                    text = "No hay otras subcarpetas disponibles.",
                    color = GrayPalette.TextMuted,
                    fontSize = 12.sp
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    destinations.forEach { (uri, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                                .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                .clickable { onPickDestination(uri) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = EditorIcons.FolderNode,
                                contentDescription = null,
                                tint = GrayPalette.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                color = GrayPalette.TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            DialogButton(
                label = "Cancelar",
                primary = false,
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss
            )
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(
    displayName: String,
    isDirectory: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isDirectory) "Eliminar subcarpeta" else "Eliminar archivo",
                color = GrayPalette.TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (isDirectory) {
                    "Se eliminará «$displayName» y todo su contenido de la carpeta en el dispositivo."
                } else {
                    "Se eliminará permanentemente «$displayName» de la carpeta seleccionada."
                },
                color = GrayPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DialogButton(
                    label = "Cancelar",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss
                )
                DialogButton(
                    label = "Eliminar",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = onConfirm
                )
            }
        }
    }
}

@Composable
private fun DialogButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .background(
                if (primary) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                RoundedCornerShape(3.dp)
            )
            .border(
                1.dp,
                if (primary) GrayPalette.TextPrimary else GrayPalette.Border,
                RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) GrayPalette.BgRoot else GrayPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DrawerActionButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Construye la lista visible en orden jerárquico. Si hay filtro de búsqueda, expande
// automáticamente las subcarpetas que contienen coincidencias por nombre o ruta relativa.
private fun buildVisibleTreeRows(
    rootUri: Uri,
    folders: List<WorkspaceFolderNode>,
    files: List<WorkspaceSvgFile>,
    expandedFolderUris: Set<String>,
    query: String
): List<TreeRowItem> {
    val foldersByParent = folders.groupBy { it.parentUri ?: rootUri }
    val filesByParent = files.groupBy { it.parentUri }

    val matchingFileParents = if (query.isEmpty()) {
        emptySet()
    } else {
        val matchingAncestors = HashSet<String>()
        val lowerQ = query.lowercase()
        val folderByRelPath = folders.associateBy { it.relativePath }
        files.filter {
            it.name.lowercase().contains(lowerQ) || it.relativePath.lowercase().contains(lowerQ)
        }.forEach { file ->
            var path = file.relativePath.substringBeforeLast('/', "")
            while (path.isNotEmpty()) {
                folderByRelPath[path]?.let { matchingAncestors.add(it.documentUri.toString()) }
                path = path.substringBeforeLast('/', "")
            }
        }
        folders.filter { it.name.lowercase().contains(lowerQ) }.forEach { f ->
            var path = f.relativePath
            while (path.isNotEmpty()) {
                folderByRelPath[path]?.let { matchingAncestors.add(it.documentUri.toString()) }
                path = path.substringBeforeLast('/', "")
            }
        }
        matchingAncestors
    }

    val out = ArrayList<TreeRowItem>()
    val lowerQ = query.lowercase()

    fun appendChildren(parentUri: Uri) {
        val childDirs = foldersByParent[parentUri].orEmpty()
        for (dir in childDirs) {
            val dirUriStr = dir.documentUri.toString()
            val matchesFilter = query.isEmpty() ||
                matchingFileParents.contains(dirUriStr) ||
                dir.name.lowercase().contains(lowerQ)
            if (!matchesFilter) continue

            val expanded = if (query.isNotEmpty()) true else expandedFolderUris.contains(dirUriStr)
            out.add(TreeRowItem.FolderRow(dir, expanded))
            if (expanded) {
                appendChildren(dir.documentUri)
            }
        }

        val childFiles = filesByParent[parentUri].orEmpty()
        for (file in childFiles) {
            if (query.isEmpty() ||
                file.name.lowercase().contains(lowerQ) ||
                file.relativePath.lowercase().contains(lowerQ)
            ) {
                out.add(TreeRowItem.FileRow(file))
            }
        }
    }

    appendChildren(rootUri)
    return out
}

private fun formatCompactSize(bytes: Long): String {
    return if (bytes >= 1024L) {
        "${((bytes * 10L) / 1024L) / 10f}KB"
    } else {
        "${bytes}B"
    }
}
