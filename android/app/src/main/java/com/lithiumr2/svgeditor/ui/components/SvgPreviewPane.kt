package com.lithiumr2.svgeditor.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Base64
import android.view.ViewGroup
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.PrivateSessionStore
import com.lithiumr2.svgeditor.editor.SvgHtmlTemplate
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SvgPreviewPane(
    validSvg: String,
    viewBox: ViewBoxBounds,
    canvasBg: CanvasBackground,
    showGrid: Boolean,
    gridStep: Double,
    gridOpacity: Double,
    gridStrokeWidth: Double,
    showCoordsCursor: Boolean,
    showCenterAxes: Boolean,
    showSymmetryGuides: Boolean,
    onCycleBackground: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleCoordsCursor: () -> Unit,
    onToggleSymmetryGuides: () -> Unit,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isShellReady by remember { mutableStateOf(false) }

    val latestSvg by rememberUpdatedState(validSvg)
    val latestViewBox by rememberUpdatedState(viewBox)
    val latestBg by rememberUpdatedState(canvasBg)
    val latestGrid by rememberUpdatedState(showGrid)
    val latestGridStep by rememberUpdatedState(gridStep)
    val latestGridOpacity by rememberUpdatedState(gridOpacity)
    val latestGridStrokeWidth by rememberUpdatedState(gridStrokeWidth)
    val latestShowCoords by rememberUpdatedState(showCoordsCursor)
    val latestCenterAxes by rememberUpdatedState(showCenterAxes)
    val latestSymmetry by rememberUpdatedState(showSymmetryGuides)

    fun pushToWebView(wv: WebView) {
        val b64 = Base64.encodeToString(latestSvg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val vb = latestViewBox
        val safeMinX = if (vb.minX.isFinite()) vb.minX else 0f
        val safeMinY = if (vb.minY.isFinite()) vb.minY else 0f
        val safeW = if (vb.width.isFinite() && vb.width > 0f) vb.width else 32f
        val safeH = if (vb.height.isFinite() && vb.height > 0f) vb.height else 32f
        val safeStep = PrivateSessionStore.clampGridStep(latestGridStep)
        val safeOpacity = PrivateSessionStore.clampGridOpacity(latestGridOpacity)
        val safeStroke = PrivateSessionStore.clampGridStrokeWidth(latestGridStrokeWidth)
        val js = "window.updateSvg('$b64', $safeMinX, $safeMinY, $safeW, $safeH, '${latestBg.id}', $latestGrid, $safeStep, $latestCenterAxes, $latestSymmetry, $safeOpacity, $safeStroke, $latestShowCoords);"
        wv.evaluateJavascript(js, null)
    }

    LaunchedEffect(
        validSvg,
        viewBox,
        canvasBg,
        showGrid,
        gridStep,
        gridOpacity,
        gridStrokeWidth,
        showCoordsCursor,
        showCenterAxes,
        showSymmetryGuides,
        isShellReady
    ) {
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
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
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
                        null,
                        SvgHtmlTemplate.buildShellHtml(),
                        "text/html",
                        "UTF-8",
                        null
                    )
                    webViewRef = this
                }
            }
        )

        // Control discreto en esquina superior izquierda: cursor de coordenadas x,y
        CornerControlChip(
            active = showCoordsCursor,
            onClick = onToggleCoordsCursor,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Icon(
                imageVector = EditorIcons.CoordsCursor,
                contentDescription = "Cursor de coordenadas",
                tint = if (showCoordsCursor) GrayPalette.TextBright else GrayPalette.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "XY",
                color = if (showCoordsCursor) GrayPalette.TextBright else GrayPalette.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }

        // Controles discretos en la esquina superior derecha: Fondo, Grid y Centro
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CornerControlChip(onClick = onCycleBackground) {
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

            CornerControlChip(active = showGrid, onClick = onToggleGrid) {
                Icon(
                    imageVector = EditorIcons.Grid,
                    contentDescription = "Rejilla",
                    tint = if (showGrid) GrayPalette.TextBright else GrayPalette.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (showGrid) "Grid ${PrivateSessionStore.formatGridStep(gridStep)}" else "Grid",
                    color = if (showGrid) GrayPalette.TextBright else GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            CornerControlChip(active = showSymmetryGuides, onClick = onToggleSymmetryGuides) {
                Icon(
                    imageVector = EditorIcons.SymmetryCenter,
                    contentDescription = "Centro / Simetría",
                    tint = if (showSymmetryGuides) GrayPalette.TextBright else GrayPalette.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Centro",
                    color = if (showSymmetryGuides) GrayPalette.TextBright else GrayPalette.TextSecondary,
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
