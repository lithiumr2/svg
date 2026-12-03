package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.SvgTemplatePreset
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

@Composable
fun NewTemplateDialog(
    fileName: String,
    isDirty: Boolean,
    onConfirmTemplate: (SvgTemplatePreset) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(SvgTemplates.PRESETS[1]) } // 32x32 por defecto

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Nuevo archivo SVG",
                color = GrayPalette.TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isDirty) {
                    "Se reemplazará el contenido actual de $fileName con cambios sin guardar."
                } else {
                    "Se reemplazará el contenido actual del editor por la plantilla elegida."
                },
                color = GrayPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SvgTemplates.PRESETS.forEach { preset ->
                    val isSelected = preset.id == selected.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = if (isSelected) GrayPalette.BgHover else GrayPalette.BgElevated,
                                shape = RoundedCornerShape(3.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) GrayPalette.TextMuted else GrayPalette.BorderSubtle,
                                shape = RoundedCornerShape(3.dp)
                            )
                            .clickable { selected = preset }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = preset.label,
                            color = if (isSelected) GrayPalette.TextBright else GrayPalette.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = preset.subtitle,
                            color = GrayPalette.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cancelar",
                    color = GrayPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text(
                    text = "Reemplazar",
                    color = GrayPalette.BgRoot,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable { onConfirmTemplate(selected) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
