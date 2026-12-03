package com.lithiumr2.svgeditor.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Cajón lateral de proyecto: centraliza cambio de carpeta, creación/apertura de archivos
// y listado de SVGs disponibles para mantener despejada la barra superior.
@Composable
fun ProjectDrawerContent(
    folderName: String?,
    files: List<WorkspaceSvgFile>,
    activeUriString: String?,
    onSelectFolder: () -> Unit,
    onRefreshFolder: () -> Unit,
    onCreateNewFile: (String?) -> Unit,
    onOpenSingleFile: () -> Unit,
    onOpenWorkspaceFile: (WorkspaceSvgFile) -> Unit
) {
    var creatingFile by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("icon.svg") }

    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .background(GrayPalette.BgSurface)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(GrayPalette.BgRoot)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = folderName ?: "Proyecto",
                color = GrayPalette.TextBright,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (folderName != null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clickable(onClick = onRefreshFolder),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = EditorIcons.Refresh,
                        contentDescription = "Recargar carpeta",
                        tint = GrayPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        // Acciones principales de gestión de archivos movidas fuera de la barra superior
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DrawerActionButton(
                label = "Nuevo archivo",
                modifier = Modifier.weight(1f),
                onClick = {
                    if (folderName != null) {
                        creatingFile = !creatingFile
                    } else {
                        onCreateNewFile(null)
                    }
                }
            )
            DrawerActionButton(
                label = "Cambiar carpeta",
                modifier = Modifier.weight(1f),
                onClick = onSelectFolder
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgRoot)
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
        ) {
            DrawerActionButton(
                label = "Abrir .svg del dispositivo",
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenSingleFile
            )
        }
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        if (creatingFile && folderName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgElevated)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BasicTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GrayPalette.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier
                        .weight(1f)
                        .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Text(
                    text = "Crear",
                    color = GrayPalette.BgRoot,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable {
                            val trimmed = newFileName.trim()
                            if (trimmed.isNotEmpty()) {
                                onCreateNewFile(trimmed)
                                creatingFile = false
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
        }

        if (folderName == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Elige una carpeta base para listar tus archivos .svg y guardar cambios automáticamente.",
                    color = GrayPalette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        } else if (files.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Sin archivos .svg en esta carpeta",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(files, key = { it.documentUri.toString() }) { file ->
                    val isActive = file.documentUri.toString() == activeUriString
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isActive) GrayPalette.BgHover else GrayPalette.BgSurface)
                            .clickable { onOpenWorkspaceFile(file) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${file.sizeBytes}B",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                }
            }
        }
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
            .padding(horizontal = 8.dp, vertical = 7.dp),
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
