package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

enum class EditorViewMode {
    CODE,
    BLOCKS
}

// Barra de pestañas de archivos abiertos con conmutador fijo Código ↔ Bloques a la derecha.
@Composable
fun EditorTabsBar(
    tabs: List<SvgTabDocument>,
    activeTabId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onAddTab: () -> Unit,
    editorMode: EditorViewMode = EditorViewMode.CODE,
    onChangeEditorMode: ((EditorViewMode) -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(GrayPalette.BgSurface),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(tabs, key = { it.id }) { tab ->
                val isActive = tab.id == activeTabId
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .background(
                            color = if (isActive) GrayPalette.BgHover else GrayPalette.BgElevated,
                            shape = RoundedCornerShape(3.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isActive) GrayPalette.TextMuted else GrayPalette.BorderSubtle,
                            shape = RoundedCornerShape(3.dp)
                        )
                        .clickable { onSelectTab(tab.id) }
                        .padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tab.isDirty) "${tab.title} *" else tab.title,
                        color = if (isActive) GrayPalette.TextBright else GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onCloseTab(tab.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "×",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .height(26.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                        .clickable(onClick = onAddTab)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tabs.isEmpty()) "+ Nuevo SVG" else "+",
                        color = GrayPalette.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (tabs.isEmpty()) 11.sp else 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (onChangeEditorMode != null) {
            VerticalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
            Row(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .height(26.dp)
                    .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModeSegmentButton(
                    label = "Código",
                    selected = editorMode == EditorViewMode.CODE,
                    onClick = { onChangeEditorMode(EditorViewMode.CODE) }
                )
                ModeSegmentButton(
                    label = "Bloques",
                    selected = editorMode == EditorViewMode.BLOCKS,
                    onClick = { onChangeEditorMode(EditorViewMode.BLOCKS) }
                )
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .background(
                color = if (selected) GrayPalette.BgHover else GrayPalette.BgRoot,
                shape = RoundedCornerShape(2.dp)
            )
            .border(
                width = 1.dp,
                color = if (selected) GrayPalette.Border else GrayPalette.BgRoot,
                shape = RoundedCornerShape(2.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) GrayPalette.TextBright else GrayPalette.TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}
