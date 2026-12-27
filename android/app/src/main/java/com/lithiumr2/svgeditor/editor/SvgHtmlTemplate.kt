package com.lithiumr2.svgeditor.editor

enum class CanvasBackground(val id: String, val label: String) {
    DARK("dark", "#141414"),
    MID("mid", "#2a2a2a"),
    LIGHT("light", "#dcdcdc"),
    CHECKER("checker", "Trama");

    fun next(): CanvasBackground {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

object SvgHtmlTemplate {

    // Plantilla HTML5 única residente en memoria: garantiza namespace SVG,
    // fondo transparente por defecto y rejilla configurable en unidades del viewBox + ejes (0,0).
    fun buildShellHtml(): String = """
<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta name="color-scheme" content="dark" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  html, body {
    color-scheme: dark;
    width: 100%;
    height: 100%;
    overflow: hidden;
    background: #141414;
    display: flex;
    align-items: center;
    justify-content: center;
    user-select: none;
    -webkit-user-select: none;
  }
  body.bg-dark { background: #141414; }
  body.bg-mid { background: #2a2a2a; }
  body.bg-light { background: #dcdcdc; }
  /* Trama en escala de grises sobria para distinguir áreas transparentes */
  body.bg-checker {
    background-color: #141414;
    background-image:
      linear-gradient(45deg, #242424 25%, transparent 25%),
      linear-gradient(-45deg, #242424 25%, transparent 25%),
      linear-gradient(45deg, transparent 75%, #242424 75%),
      linear-gradient(-45deg, transparent 75%, #242424 75%);
    background-size: 16px 16px;
    background-position: 0 0, 0 8px, 8px -8px, -8px 0;
  }
  #frame-wrap {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    background: transparent !important;
    border: 1px dashed rgba(170, 170, 170, 0.35);
    flex-shrink: 0;
  }
  body.bg-light #frame-wrap {
    border-color: rgba(45, 45, 45, 0.40);
  }
  #svg-stage {
    width: 100%;
    height: 100%;
    background: transparent !important;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  svg {
    width: 100%;
    height: 100%;
    display: block;
    background: transparent;
  }
  #svg-stage > svg {
    width: 100% !important;
    height: 100% !important;
    max-width: none !important;
    max-height: none !important;
    background: transparent !important;
    display: block;
  }
  #grid-overlay {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    background: transparent !important;
    display: none;
  }
  #grid-overlay.visible {
    display: block;
  }
  /* Cursor minimalista de coordenadas: líneas finas y lectura discreta en esquina inferior izquierda */
  #cursor-overlay {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    display: none;
    z-index: 4;
  }
  #cursor-overlay.visible {
    display: block;
  }
  #coords-chip {
    position: fixed;
    left: 8px;
    bottom: 8px;
    pointer-events: none;
    display: none;
    font-family: monospace;
    font-size: 10px;
    line-height: 1;
    letter-spacing: 0.2px;
    padding: 4px 6px;
    border-radius: 3px;
    border: 1px solid rgba(255, 255, 255, 0.16);
    background: rgba(15, 15, 15, 0.72);
    color: rgba(232, 232, 232, 0.92);
    z-index: 10;
    font-variant-numeric: tabular-nums;
  }
  body.bg-light #coords-chip {
    border-color: rgba(0, 0, 0, 0.18);
    background: rgba(242, 242, 242, 0.78);
    color: rgba(20, 20, 20, 0.9);
  }
  #coords-chip.visible {
    display: block;
  }
</style>
</head>
<body class="bg-dark">
  <div id="frame-wrap">
    <div id="svg-stage"></div>
    <svg id="grid-overlay" preserveAspectRatio="xMidYMid meet"></svg>
    <svg id="cursor-overlay" preserveAspectRatio="xMidYMid meet">
      <line id="cursor-v" stroke-width="0.6" vector-effect="non-scaling-stroke" />
      <line id="cursor-h" stroke-width="0.6" vector-effect="non-scaling-stroke" />
      <circle id="cursor-dot" r="0" stroke="none" />
    </svg>
  </div>
  <div id="coords-chip"></div>
  <script>
    function decodeUtf8Base64(b64) {
      var bin = atob(b64);
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) {
        bytes[i] = bin.charCodeAt(i);
      }
      if (typeof TextDecoder !== 'undefined') {
        return new TextDecoder('utf-8').decode(bytes);
      }
      return decodeURIComponent(escape(bin));
    }

    function sizeFrame(vw, vh) {
      var wrap = document.getElementById('frame-wrap');
      var rootW = document.documentElement.clientWidth || window.innerWidth || 240;
      var rootH = document.documentElement.clientHeight || window.innerHeight || 240;
      var maxW = Math.max(64, rootW - 28);
      var maxH = Math.max(64, rootH - 20);
      var ratio = (vw > 0 && vh > 0) ? (vw / vh) : 1;
      var w = maxW;
      var h = w / ratio;
      if (h > maxH) {
        h = maxH;
        w = h * ratio;
      }
      wrap.style.width = Math.round(w) + 'px';
      wrap.style.height = Math.round(h) + 'px';
    }

    // Dibuja la cuadrícula con paso, opacidad y grosor configurables,
    // además de los ejes de origen (0,0) y las guías centrales / simetría.
    function renderGrid(minX, minY, vw, vh, isLight, showGrid, gridStep, showAxes, showSymmetry, gridOpacity, gridStrokeWidth) {
      var grid = document.getElementById('grid-overlay');
      grid.setAttribute('viewBox', minX + ' ' + minY + ' ' + vw + ' ' + vh);
      var op = Math.min(0.90, Math.max(0.05, Number(gridOpacity) || 0.14));
      var majorOp = Math.min(0.95, op * 1.65);
      var sw = Math.min(3.0, Math.max(0.25, Number(gridStrokeWidth) || 0.5));
      var majorSw = Math.min(3.5, sw * 1.25);
      var rgb = isLight ? '0,0,0' : '255,255,255';
      var strokeColor = 'rgba(' + rgb + ',' + op.toFixed(3) + ')';
      var majorColor = 'rgba(' + rgb + ',' + majorOp.toFixed(3) + ')';
      var axisColor = isLight ? 'rgba(0,0,0,0.34)' : 'rgba(255,255,255,0.32)';
      var symColor = isLight ? 'rgba(0,0,0,0.42)' : 'rgba(255,255,255,0.40)';

      var lines = [];
      var maxX = minX + vw;
      var maxY = minY + vh;

      if (showGrid) {
        var step = Math.max(0.25, Number(gridStep) || 8);
        var maxSpan = Math.max(vw, vh);
        // Evita saturar el lienzo si el viewBox es muy grande para el paso elegido
        while (maxSpan / step > 96) {
          step *= 2;
        }
        var startX = Math.ceil(minX / step) * step;
        for (var x = startX; x < maxX - 1e-6; x += step) {
          if (Math.abs(x - minX) < 1e-6) continue;
          var isZeroX = Math.abs(x) < 1e-6;
          if (showAxes && isZeroX) continue;
          var isMajorX = Math.abs(Math.round(x / (step * 4)) * (step * 4) - x) < 1e-6;
          var cx = isMajorX ? majorColor : strokeColor;
          var sx = isMajorX ? majorSw : sw;
          lines.push('<line x1="' + x + '" y1="' + minY + '" x2="' + x + '" y2="' + maxY + '" stroke="' + cx + '" stroke-width="' + sx.toFixed(2) + '" vector-effect="non-scaling-stroke" />');
        }
        var startY = Math.ceil(minY / step) * step;
        for (var y = startY; y < maxY - 1e-6; y += step) {
          if (Math.abs(y - minY) < 1e-6) continue;
          var isZeroY = Math.abs(y) < 1e-6;
          if (showAxes && isZeroY) continue;
          var isMajorY = Math.abs(Math.round(y / (step * 4)) * (step * 4) - y) < 1e-6;
          var cy = isMajorY ? majorColor : strokeColor;
          var sy = isMajorY ? majorSw : sw;
          lines.push('<line x1="' + minX + '" y1="' + y + '" x2="' + maxX + '" y2="' + y + '" stroke="' + cy + '" stroke-width="' + sy.toFixed(2) + '" vector-effect="non-scaling-stroke" />');
        }
      }

      if (showAxes) {
        if (minX <= 0 && maxX >= 0) {
          lines.push('<line x1="0" y1="' + minY + '" x2="0" y2="' + maxY + '" stroke="' + axisColor + '" stroke-width="0.65" vector-effect="non-scaling-stroke" />');
        }
        if (minY <= 0 && maxY >= 0) {
          lines.push('<line x1="' + minX + '" y1="0" x2="' + maxX + '" y2="0" stroke="' + axisColor + '" stroke-width="0.65" vector-effect="non-scaling-stroke" />');
        }
      }

      if (showSymmetry) {
        var midX = minX + vw / 2;
        var midY = minY + vh / 2;
        var arm = Math.min(vw, vh) * 0.04;
        lines.push('<line x1="' + midX + '" y1="' + minY + '" x2="' + midX + '" y2="' + maxY + '" stroke="' + symColor + '" stroke-width="0.7" stroke-dasharray="3,2.5" vector-effect="non-scaling-stroke" />');
        lines.push('<line x1="' + minX + '" y1="' + midY + '" x2="' + maxX + '" y2="' + midY + '" stroke="' + symColor + '" stroke-width="0.7" stroke-dasharray="3,2.5" vector-effect="non-scaling-stroke" />');
        lines.push('<line x1="' + (midX - arm) + '" y1="' + midY + '" x2="' + (midX + arm) + '" y2="' + midY + '" stroke="' + symColor + '" stroke-width="1.1" vector-effect="non-scaling-stroke" />');
        lines.push('<line x1="' + midX + '" y1="' + (midY - arm) + '" x2="' + midX + '" y2="' + (midY + arm) + '" stroke="' + symColor + '" stroke-width="1.1" vector-effect="non-scaling-stroke" />');
      }

      grid.innerHTML = lines.join('');
    }

    var __cursorEnabled = true;
    var __vb = { minX: 0, minY: 0, vw: 32, vh: 32, isLight: false };

    function fmtCoord(n) {
      var r = Math.round(n * 10) / 10;
      return Math.abs(r - Math.round(r)) < 1e-6 ? String(Math.round(r)) : r.toFixed(1);
    }

    function hideCoordsCursor() {
      document.getElementById('cursor-overlay').classList.remove('visible');
      document.getElementById('coords-chip').classList.remove('visible');
    }

    function updateCoordsCursor(clientX, clientY) {
      if (!__cursorEnabled) {
        hideCoordsCursor();
        return;
      }
      var wrap = document.getElementById('frame-wrap');
      var rect = wrap.getBoundingClientRect();
      if (rect.width <= 0 || rect.height <= 0) return;

      var relX = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
      var relY = Math.min(1, Math.max(0, (clientY - rect.top) / rect.height));
      var svgX = __vb.minX + relX * __vb.vw;
      var svgY = __vb.minY + relY * __vb.vh;

      var overlay = document.getElementById('cursor-overlay');
      var cv = document.getElementById('cursor-v');
      var ch = document.getElementById('cursor-h');
      var dot = document.getElementById('cursor-dot');
      var chip = document.getElementById('coords-chip');

      var stroke = __vb.isLight ? 'rgba(0,0,0,0.40)' : 'rgba(255,255,255,0.42)';
      overlay.setAttribute('viewBox', __vb.minX + ' ' + __vb.minY + ' ' + __vb.vw + ' ' + __vb.vh);
      cv.setAttribute('x1', svgX);
      cv.setAttribute('y1', __vb.minY);
      cv.setAttribute('x2', svgX);
      cv.setAttribute('y2', __vb.minY + __vb.vh);
      cv.setAttribute('stroke', stroke);

      ch.setAttribute('x1', __vb.minX);
      ch.setAttribute('y1', svgY);
      ch.setAttribute('x2', __vb.minX + __vb.vw);
      ch.setAttribute('y2', svgY);
      ch.setAttribute('stroke', stroke);

      var dotR = Math.max(__vb.vw, __vb.vh) * 0.006;
      dot.setAttribute('cx', svgX);
      dot.setAttribute('cy', svgY);
      dot.setAttribute('r', dotR);
      dot.setAttribute('fill', __vb.isLight ? 'rgba(0,0,0,0.72)' : 'rgba(255,255,255,0.82)');

      chip.textContent = 'x: ' + fmtCoord(svgX) + '  y: ' + fmtCoord(svgY);
      overlay.classList.add('visible');
      chip.classList.add('visible');
    }

    document.body.addEventListener('pointerdown', function(e) {
      updateCoordsCursor(e.clientX, e.clientY);
    });
    document.body.addEventListener('pointermove', function(e) {
      if (e.pointerType === 'mouse' || e.buttons > 0 || e.pressure > 0) {
        updateCoordsCursor(e.clientX, e.clientY);
      }
    });
    document.body.addEventListener('pointerup', hideCoordsCursor);
    document.body.addEventListener('pointercancel', hideCoordsCursor);
    document.body.addEventListener('pointerleave', hideCoordsCursor);

    window.__lastState = null;

    window.updateSvg = function(b64Svg, minX, minY, vw, vh, bgMode, showGrid, gridStep, showAxes, showSymmetry, gridOpacity, gridStrokeWidth, showCoordsCursor) {
      window.__lastState = [b64Svg, minX, minY, vw, vh, bgMode, showGrid, gridStep, showAxes, showSymmetry, gridOpacity, gridStrokeWidth, showCoordsCursor];
      __cursorEnabled = showCoordsCursor !== false;
      __vb = {
        minX: Number(minX) || 0,
        minY: Number(minY) || 0,
        vw: Math.max(0.001, Number(vw) || 32),
        vh: Math.max(0.001, Number(vh) || 32),
        isLight: bgMode === 'light'
      };
      if (!__cursorEnabled) hideCoordsCursor();

      document.body.className = 'bg-' + bgMode;
      sizeFrame(__vb.vw, __vb.vh);

      try {
        var svgText = decodeUtf8Base64(b64Svg);
        // Asegura namespace SVG si el usuario omitió xmlns="http://www.w3.org/2000/svg"
        if (!/xmlns\s*=/.test(svgText)) {
          svgText = svgText.replace(/<svg(\s|>)/i, '<svg xmlns="http://www.w3.org/2000/svg"$1');
        }
        var parser = new DOMParser();
        var doc = parser.parseFromString(svgText, 'image/svg+xml');
        var parsedSvg = doc.documentElement;
        if (parsedSvg && parsedSvg.nodeName.toLowerCase() === 'svg') {
          if (!parsedSvg.getAttribute('viewBox')) {
            parsedSvg.setAttribute('viewBox', __vb.minX + ' ' + __vb.minY + ' ' + __vb.vw + ' ' + __vb.vh);
          }
          parsedSvg.removeAttribute('width');
          parsedSvg.removeAttribute('height');
          parsedSvg.setAttribute('preserveAspectRatio', 'xMidYMid meet');
          parsedSvg.style.background = 'transparent';

          var stage = document.getElementById('svg-stage');
          stage.innerHTML = '';
          stage.appendChild(document.importNode(parsedSvg, true));
        }
      } catch (e) {
        // Conserva el último render válido ante SVG incompleto
      }

      var grid = document.getElementById('grid-overlay');
      if (showGrid || showAxes || showSymmetry) {
        renderGrid(__vb.minX, __vb.minY, __vb.vw, __vb.vh, __vb.isLight, !!showGrid, gridStep, !!showAxes, !!showSymmetry, gridOpacity, gridStrokeWidth);
        grid.classList.add('visible');
      } else {
        grid.classList.remove('visible');
      }
    };

    function refreshLayout() {
      if (window.__lastState) {
        var s = window.__lastState;
        sizeFrame(s[3], s[4]);
      }
    }

    window.addEventListener('resize', refreshLayout);
    if (typeof ResizeObserver !== 'undefined') {
      new ResizeObserver(refreshLayout).observe(document.documentElement);
    }
  </script>
</body>
</html>
    """.trimIndent()
}
