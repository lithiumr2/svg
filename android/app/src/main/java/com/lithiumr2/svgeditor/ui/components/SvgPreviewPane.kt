package com.lithiumr2.svgeditor.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Base64
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.SvgHtmlTemplate
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SvgPreviewPane(
    validSvg: String,
    viewBox: ViewBoxBounds,
    metrics: SvgMetrics,
    validationError: SvgValidationResult.Invalid?,
    canvasBg: CanvasBackground,
    showGrid: Boolean,
    onCycleBackground: () -> Unit,
    onToggleGrid: () -> Unit,
    onFormatClick: () -> Unit,
    onMinifyClick: () -> Unit,
    onOpenLayers: () -> Unit,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isShellReady by remember { mutableStateOf(false) }

    fun pushToWebView(wv: WebView) {
        val b64 = Base64.encodeToString(validSvg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val js = "window.updateSvg('$b64', ${viewBox.minX}, ${viewBox.minY}, ${viewBox.width}, ${viewBox.height}, '${canvasBg.id}', $showGrid);"
        wv.evaluateJavascript(js, null)
    }

    LaunchedEffect(validSvg, viewBox, canvasBg, showGrid, isShellReady) {
        val wv = webViewRef
        if (wv != null && isShellReady) {
            pushToWebView(wv)
        }
    }

    Box(modifier = modifier.background(GrayPalette.BgSurface)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(AndroidColor.parseColor("#141414"))
                    settings.javaScriptEnabled = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isShellReady = true
                            view?.let { pushToWebView(it) }
                        }
                    }
                    loadDataWithBaseURL(
                        "https://localhost/",
                        SvgHtmlTemplate.buildShellHtml(),
                        "text/html",
                        "UTF-8",
                        null
                    )
                    webViewRef = this
                }
            }
        )

        // Esquina superior izquierda: alternar fondo del lienzo
        CornerControlChip(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            onClick = onCycleBackground
        ) {
            Icon(
                imageVector = EditorIcons.ContrastBg,
                contentDescription = "Fondo del lienzo",
                tint = GrayPalette.TextPrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = canvasBg.label,
                color = GrayPalette.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }

        // Esquina superior derecha: alternar rejilla de referencia
        CornerControlChip(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            active = showGrid,
            onClick = onToggleGrid
        ) {
            Icon(
                imageVector = EditorIcons.Grid,
                contentDescription = "Rejilla",
                tint = if (showGrid) GrayPalette.TextBright else GrayPalette.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Grid",
                color = if (showGrid) GrayPalette.TextBright else GrayPalette.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }

        // Esquina inferior izquierda: error XML de C++ (o métricas discretas si es válido)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(GrayPalette.BgElevated.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (validationError != null) {
                Text(
                    text = "L${validationError.line} · ${validationError.message}",
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "${metrics.nodeCount}n · ${metrics.byteCount}B",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }

        // Esquina inferior derecha: Formatear / Minificar (C++) y Hoja de Capas
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CornerControlChip(onClick = onFormatClick) {
                Icon(
                    imageVector = EditorIcons.FormatCode,
                    contentDescription = "Formatear SVG",
                    tint = GrayPalette.TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Fmt",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            CornerControlChip(onClick = onMinifyClick) {
                Text(
                    text = "Min",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            CornerControlChip(onClick = onOpenLayers) {
                Icon(
                    imageVector = EditorIcons.Layers,
                    contentDescription = "Capas SVG",
                    tint = GrayPalette.TextPrimary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Capas (${metrics.nodeCount})",
                    color = GrayPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun CornerControlChip(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .background(
                color = if (active) GrayPalette.BgHover else GrayPalette.BgElevated.copy(alpha = 0.9f),
                shape = RoundedCornerShape(3.dp)
            )
            .border(
                width = 1.dp,
                color = if (active) GrayPalette.TextMuted else GrayPalette.Border,
                shape = RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        content()
    }
}
