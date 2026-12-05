package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

data class SvgShortcut(
    val label: String,
    val snippet: String,
    val cursorOffsetFromEnd: Int = 0
)

// Barra táctil inferior ordenada por frecuencia: Tab configurable (2/4 espacios), símbolos y primitivas.
fun buildSvgShortcuts(tabWidth: Int): List<SvgShortcut> {
    val spaces = " ".repeat(if (tabWidth == 4) 4 else 2)
    return listOf(
        SvgShortcut("Tab", spaces),
        SvgShortcut("<", "<"),
        SvgShortcut(">", ">"),
        SvgShortcut("/>", "/>"),
        SvgShortcut("/", "/"),
        SvgShortcut("=", "="),
        SvgShortcut("\"", "\""),
        SvgShortcut("#", "#"),
        SvgShortcut("<g>", "<g>\n$spaces\n</g>", 5),
        SvgShortcut("<rect />", "<rect x=\"\" y=\"\" width=\"\" height=\"\" />", 28),
        SvgShortcut("<circle />", "<circle cx=\"\" cy=\"\" r=\"\" />", 16),
        SvgShortcut("<path d=\"\" />", "<path d=\"\" />", 4),
        SvgShortcut("cx=\"\"", "cx=\"\"", 1),
        SvgShortcut("cy=\"\"", "cy=\"\"", 1),
        SvgShortcut("r=\"\"", "r=\"\"", 1),
        SvgShortcut("#region", "<!-- #region Nombre -->\n\n<!-- #endregion -->", 19)
    )
}

@Composable
fun ShortcutKeyboardBar(
    tabWidth: Int,
    onInsert: (SvgShortcut) -> Unit,
    modifier: Modifier = Modifier
) {
    val shortcuts = remember(tabWidth) { buildSvgShortcuts(tabWidth) }

    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(GrayPalette.BgSurface),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(shortcuts) { shortcut ->
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .clickable { onInsert(shortcut) }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = shortcut.label,
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
            }
        }
    }
}
