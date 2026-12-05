package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Barra superior única de 44 dp: menú lateral + archivo/carpeta a la izquierda;
// Deshacer, Rehacer, Herramientas/Capas, Configuración y Guardar directo a la derecha.
@Composable
fun TopToolbar(
    title: String,
    isDirty: Boolean,
    hasActiveTab: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onToggleDrawer: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenToolsAndLayers: () -> Unit,
    onOpenSettings: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(GrayPalette.BgRoot)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarIconButton(
                icon = EditorIcons.MenuFolder,
                contentDesc = "Menú de proyecto",
                onClick = onToggleDrawer
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (hasActiveTab && isDirty) "$title *" else title,
                color = if (hasActiveTab) GrayPalette.TextPrimary else GrayPalette.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            ToolbarIconButton(
                icon = EditorIcons.Undo,
                contentDesc = "Deshacer",
                enabled = hasActiveTab && canUndo,
                onClick = onUndo
            )
            ToolbarIconButton(
                icon = EditorIcons.Redo,
                contentDesc = "Rehacer",
                enabled = hasActiveTab && canRedo,
                onClick = onRedo
            )
            ToolbarIconButton(
                icon = EditorIcons.Layers,
                contentDesc = "Herramientas y capas",
                enabled = hasActiveTab,
                onClick = onOpenToolsAndLayers
            )
            ToolbarIconButton(
                icon = EditorIcons.SettingsGear,
                contentDesc = "Configuración",
                enabled = true,
                onClick = onOpenSettings
            )
            ToolbarIconButton(
                icon = EditorIcons.SaveFile,
                contentDesc = "Guardar en carpeta",
                enabled = hasActiveTab,
                onClick = onSave
            )
        }
    }
    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (enabled) GrayPalette.TextSecondary else GrayPalette.TextMuted,
            modifier = Modifier.size(17.dp)
        )
    }
}
