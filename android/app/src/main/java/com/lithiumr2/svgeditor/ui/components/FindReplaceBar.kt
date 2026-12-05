package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Barra compacta de Buscar y Reemplazar sobre el archivo activo, diseñada en escala de grises sobria.
@Composable
fun FindReplaceBar(
    findQuery: String,
    replaceQuery: String,
    matchCase: Boolean,
    matchCount: Int,
    activeMatchIndex: Int,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Fila 1: Buscar + contador + Aa + prev/next + cerrar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .background(GrayPalette.BgSurface, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (findQuery.isEmpty()) {
                    Text(
                        text = "Buscar en archivo…",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
                BasicTextField(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = if (findQuery.isEmpty()) {
                    "0/0"
                } else if (matchCount == 0) {
                    "0/0"
                } else {
                    "${activeMatchIndex + 1}/$matchCount"
                },
                color = if (matchCount > 0) GrayPalette.TextPrimary else GrayPalette.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )

            MiniActionKey(
                label = "Aa",
                active = matchCase,
                onClick = onToggleMatchCase
            )
            MiniActionKey(
                label = "↑",
                enabled = matchCount > 0,
                onClick = onPrevMatch
            )
            MiniActionKey(
                label = "↓",
                enabled = matchCount > 0,
                onClick = onNextMatch
            )
            MiniActionKey(
                label = "×",
                onClick = onClose
            )
        }

        // Fila 2: Reemplazar + botones Reemp / Todo
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .background(GrayPalette.BgSurface, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (replaceQuery.isEmpty()) {
                    Text(
                        text = "Reemplazar con…",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
                BasicTextField(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            MiniActionKey(
                label = "Reemp",
                enabled = matchCount > 0,
                onClick = onReplaceOne
            )
            MiniActionKey(
                label = "Todo",
                enabled = matchCount > 0,
                onClick = onReplaceAll
            )
        }
    }
    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
}

@Composable
private fun MiniActionKey(
    label: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(30.dp)
            .background(
                if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                RoundedCornerShape(3.dp)
            )
            .border(
                1.dp,
                if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                RoundedCornerShape(3.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                active -> GrayPalette.BgRoot
                enabled -> GrayPalette.TextPrimary
                else -> GrayPalette.TextMuted
            },
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
