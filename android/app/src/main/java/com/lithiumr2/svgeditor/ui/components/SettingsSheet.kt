package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.EditorPreferences
import com.lithiumr2.svgeditor.editor.PrivateSessionStore
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Hoja modal de Configuración en escala de grises: aplica cambios en tiempo real
// sobre Editor, Visor SVG y Núcleo C++ sin reiniciar el texto ni el historial en memoria.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: EditorPreferences,
    onUpdatePreferences: (EditorPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GrayPalette.BgSurface,
        contentColor = GrayPalette.TextPrimary,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Configuración",
                    color = GrayPalette.TextBright,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactActionChip(
                        label = "Restablecer",
                        onClick = {
                            onUpdatePreferences(
                                EditorPreferences(previewFraction = preferences.previewFraction)
                            )
                        }
                    )
                    CompactActionChip(label = "Listo", onClick = onDismiss)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Bloque 1: Editor
                SectionHeader(title = "Editor")

                SettingStepperRow(
                    label = "Tamaño de fuente",
                    valueLabel = "${preferences.fontSizeSp} sp",
                    canDec = preferences.fontSizeSp > 11,
                    canInc = preferences.fontSizeSp < 18,
                    onDec = {
                        onUpdatePreferences(
                            preferences.copy(fontSizeSp = (preferences.fontSizeSp - 1).coerceIn(11, 18))
                        )
                    },
                    onInc = {
                        onUpdatePreferences(
                            preferences.copy(fontSizeSp = (preferences.fontSizeSp + 1).coerceIn(11, 18))
                        )
                    }
                )

                SettingSegmentedRow(
                    label = "Ancho de tabulación",
                    options = listOf(2 to "2 esp.", 4 to "4 esp."),
                    selected = preferences.tabWidth,
                    onSelect = { w -> onUpdatePreferences(preferences.copy(tabWidth = w)) }
                )

                SettingToggleRow(
                    label = "Ajuste de línea (Word Wrap)",
                    checked = preferences.wordWrap,
                    onToggle = { onUpdatePreferences(preferences.copy(wordWrap = !preferences.wordWrap)) }
                )

                SettingToggleRow(
                    label = "Mostrar números de línea",
                    checked = preferences.showLineNumbers,
                    onToggle = {
                        onUpdatePreferences(preferences.copy(showLineNumbers = !preferences.showLineNumbers))
                    }
                )

                SettingToggleRow(
                    label = "Autoguardado en carpeta",
                    checked = preferences.autosaveEnabled,
                    onToggle = {
                        onUpdatePreferences(preferences.copy(autosaveEnabled = !preferences.autosaveEnabled))
                    }
                )

                if (preferences.autosaveEnabled) {
                    SettingSegmentedRow(
                        label = "Intervalo de autoguardado",
                        options = listOf(
                            500L to "500 ms",
                            1000L to "1 s",
                            2000L to "2 s"
                        ),
                        selected = preferences.autosaveIntervalMs,
                        onSelect = { ms ->
                            onUpdatePreferences(preferences.copy(autosaveIntervalMs = ms))
                        }
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

                // Bloque 2: Visor SVG
                SectionHeader(title = "Visor SVG")

                SettingSegmentedRow(
                    label = "Fondo por defecto",
                    options = listOf(
                        CanvasBackground.DARK.id to "Oscuro",
                        CanvasBackground.MID.id to "Gris",
                        CanvasBackground.LIGHT.id to "Claro",
                        CanvasBackground.CHECKER.id to "Trama"
                    ),
                    selected = preferences.canvasBgId,
                    onSelect = { bg -> onUpdatePreferences(preferences.copy(canvasBgId = bg)) }
                )

                SettingToggleRow(
                    label = "Mostrar cuadrícula (Grid)",
                    checked = preferences.showGrid,
                    onToggle = {
                        onUpdatePreferences(preferences.copy(showGrid = !preferences.showGrid))
                    }
                )

                SettingGridStepRow(
                    value = preferences.gridStep,
                    onChange = { nextStep ->
                        onUpdatePreferences(
                            preferences.copy(gridStep = PrivateSessionStore.clampGridStep(nextStep))
                        )
                    }
                )

                SettingGridOpacityRow(
                    value = preferences.gridOpacity,
                    onChange = { nextOpacity ->
                        onUpdatePreferences(
                            preferences.copy(
                                gridOpacity = PrivateSessionStore.clampGridOpacity(nextOpacity)
                            )
                        )
                    }
                )

                SettingGridStrokeRow(
                    value = preferences.gridStrokeWidth,
                    onChange = { nextStroke ->
                        onUpdatePreferences(
                            preferences.copy(
                                gridStrokeWidth = PrivateSessionStore.clampGridStrokeWidth(nextStroke)
                            )
                        )
                    }
                )

                SettingToggleRow(
                    label = "Cursor de coordenadas (x, y)",
                    subtitle = "Líneas finas y lectura discreta al tocar el visor",
                    checked = preferences.showCoordsCursor,
                    onToggle = {
                        onUpdatePreferences(
                            preferences.copy(showCoordsCursor = !preferences.showCoordsCursor)
                        )
                    }
                )

                SettingToggleRow(
                    label = "Ejes de origen (0,0)",
                    checked = preferences.showCenterAxes,
                    onToggle = {
                        onUpdatePreferences(preferences.copy(showCenterAxes = !preferences.showCenterAxes))
                    }
                )

                SettingToggleRow(
                    label = "Guías de centro / simetría",
                    subtitle = "Líneas medias del viewBox y cruz central",
                    checked = preferences.showSymmetryGuides,
                    onToggle = {
                        onUpdatePreferences(
                            preferences.copy(showSymmetryGuides = !preferences.showSymmetryGuides)
                        )
                    }
                )

                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

                // Bloque 3: Rendimiento y núcleo C++
                SectionHeader(title = "Rendimiento y núcleo C++")

                SettingSegmentedRow(
                    label = "Debounce de renderizado",
                    options = listOf(50L to "50 ms", 100L to "100 ms", 250L to "250 ms"),
                    selected = preferences.renderDebounceMs,
                    onSelect = { ms -> onUpdatePreferences(preferences.copy(renderDebounceMs = ms)) }
                )

                SettingToggleRow(
                    label = "Usar motor nativo C++ (JNI)",
                    subtitle = if (preferences.useNativeCppEngine) {
                        "Análisis y formateo XML en C++17"
                    } else {
                        "Modo alternativo en Kotlin puro"
                    },
                    checked = preferences.useNativeCppEngine,
                    onToggle = {
                        onUpdatePreferences(
                            preferences.copy(useNativeCppEngine = !preferences.useNativeCppEngine)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = GrayPalette.TextMuted,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp
    )
}

@Composable
private fun SettingToggleRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = GrayPalette.TextPrimary,
                fontSize = 12.sp
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .background(
                    if (checked) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                    RoundedCornerShape(3.dp)
                )
                .border(
                    1.dp,
                    if (checked) GrayPalette.TextPrimary else GrayPalette.Border,
                    RoundedCornerShape(3.dp)
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) GrayPalette.BgRoot else GrayPalette.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SettingStepperRow(
    label: String,
    valueLabel: String,
    canDec: Boolean,
    canInc: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontSize = 12.sp
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StepperButton(label = "-", enabled = canDec, onClick = onDec)
            Text(
                text = valueLabel,
                color = GrayPalette.TextBright,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            StepperButton(label = "+", enabled = canInc, onClick = onInc)
        }
    }
}

@Composable
private fun StepperButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(32.dp)
            .height(28.dp)
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) GrayPalette.TextPrimary else GrayPalette.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun <T> SettingSegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontSize = 12.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, optLabel) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable { onSelect(value) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = optLabel,
                        color = if (active) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingGridStepRow(
    value: Double,
    onChange: (Double) -> Unit
) {
    val formatted = PrivateSessionStore.formatGridStep(value)
    var draft by remember { mutableStateOf(formatted) }

    // Sincroniza el campo solo si el valor externo cambió a un número distinto al borrador actual.
    LaunchedEffect(formatted) {
        val parsedDraft = draft.replace(',', '.').toDoubleOrNull()
        if (parsedDraft == null || kotlin.math.abs(parsedDraft - value) > 1e-6) {
            draft = formatted
        }
    }

    val delta = if (value < 2.0) 0.5 else 1.0
    val presets = listOf(1.0, 4.0, 5.0, 8.0, 10.0, 16.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Paso de Grid (viewBox)",
                    color = GrayPalette.TextPrimary,
                    fontSize = 12.sp
                )
                Text(
                    text = "Cualquier número (0.25 – 500)",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StepperButton(
                    label = "-",
                    enabled = value > PrivateSessionStore.MIN_GRID_STEP,
                    onClick = {
                        val next = PrivateSessionStore.clampGridStep(value - delta)
                        draft = PrivateSessionStore.formatGridStep(next)
                        onChange(next)
                    }
                )
                BasicTextField(
                    value = draft,
                    onValueChange = { raw ->
                        val cleaned = raw.replace(',', '.').filter { it.isDigit() || it == '.' }.take(7)
                        if (cleaned.count { it == '.' } <= 1) {
                            draft = cleaned
                            val parsed = cleaned.toDoubleOrNull()
                            if (parsed != null && parsed >= PrivateSessionStore.MIN_GRID_STEP && parsed <= PrivateSessionStore.MAX_GRID_STEP) {
                                onChange(parsed)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TextStyle(
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier
                        .width(64.dp)
                        .height(28.dp)
                        .background(GrayPalette.BgSurface, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
                StepperButton(
                    label = "+",
                    enabled = value < PrivateSessionStore.MAX_GRID_STEP,
                    onClick = {
                        val next = PrivateSessionStore.clampGridStep(value + delta)
                        draft = PrivateSessionStore.formatGridStep(next)
                        onChange(next)
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            presets.forEach { preset ->
                val active = kotlin.math.abs(value - preset) < 1e-6
                val label = PrivateSessionStore.formatGridStep(preset)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable {
                            draft = label
                            onChange(preset)
                        }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingGridOpacityRow(
    value: Double,
    onChange: (Double) -> Unit
) {
    val safe = PrivateSessionStore.clampGridOpacity(value)
    val percent = kotlin.math.round(safe * 100.0).toInt()
    val presets = listOf(0.10, 0.20, 0.35, 0.50, 0.75)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Opacidad de Grid",
                color = GrayPalette.TextPrimary,
                fontSize = 12.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StepperButton(
                    label = "-",
                    enabled = safe > PrivateSessionStore.MIN_GRID_OPACITY + 1e-6,
                    onClick = { onChange(PrivateSessionStore.clampGridOpacity(safe - 0.05)) }
                )
                Text(
                    text = "$percent%",
                    color = GrayPalette.TextBright,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.width(42.dp),
                    textAlign = TextAlign.Center
                )
                StepperButton(
                    label = "+",
                    enabled = safe < PrivateSessionStore.MAX_GRID_OPACITY - 1e-6,
                    onClick = { onChange(PrivateSessionStore.clampGridOpacity(safe + 0.05)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            presets.forEach { preset ->
                val active = kotlin.math.abs(safe - preset) < 0.02
                val label = "${kotlin.math.round(preset * 100.0).toInt()}%"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable { onChange(preset) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingGridStrokeRow(
    value: Double,
    onChange: (Double) -> Unit
) {
    val safe = PrivateSessionStore.clampGridStrokeWidth(value)
    val presets = listOf(0.25, 0.5, 1.0, 1.5, 2.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Grosor de Grid",
                color = GrayPalette.TextPrimary,
                fontSize = 12.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StepperButton(
                    label = "-",
                    enabled = safe > PrivateSessionStore.MIN_GRID_STROKE + 1e-6,
                    onClick = { onChange(PrivateSessionStore.clampGridStrokeWidth(safe - 0.25)) }
                )
                Text(
                    text = "${PrivateSessionStore.formatGridStrokeWidth(safe)} px",
                    color = GrayPalette.TextBright,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.width(50.dp),
                    textAlign = TextAlign.Center
                )
                StepperButton(
                    label = "+",
                    enabled = safe < PrivateSessionStore.MAX_GRID_STROKE - 1e-6,
                    onClick = { onChange(PrivateSessionStore.clampGridStrokeWidth(safe + 0.25)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            presets.forEach { preset ->
                val active = kotlin.math.abs(safe - preset) < 1e-6
                val label = PrivateSessionStore.formatGridStrokeWidth(preset)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable { onChange(preset) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactActionChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
