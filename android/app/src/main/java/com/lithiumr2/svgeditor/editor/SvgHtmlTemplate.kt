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
    // ajuste automático al contenedor mediante ResizeObserver y escalado 100%.
    fun buildShellHtml(): String = """
<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  html, body {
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
  body.bg-checker {
    background-color: #141414;
    background-image:
      linear-gradient(45deg, #1f1f1f 25%, transparent 25%),
      linear-gradient(-45deg, #1f1f1f 25%, transparent 25%),
      linear-gradient(45deg, transparent 75%, #1f1f1f 75%),
      linear-gradient(-45deg, transparent 75%, #1f1f1f 75%);
    background-size: 16px 16px;
    background-position: 0 0, 0 8px, 8px -8px, -8px 0;
  }
  #frame-wrap {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    border: 1px dashed #666666;
    flex-shrink: 0;
  }
  body.bg-light #frame-wrap {
    border-color: #777777;
  }
  #svg-stage {
    width: 100%;
    height: 100%;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  svg {
    width: 100%;
    height: 100%;
    display: block;
  }
  #svg-stage > svg {
    width: 100% !important;
    height: 100% !important;
    max-width: none !important;
    max-height: none !important;
    display: block;
  }
  #grid-overlay {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    display: none;
  }
  #grid-overlay.visible {
    display: block;
  }
</style>
</head>
<body class="bg-dark">
  <div id="frame-wrap">
    <div id="svg-stage"></div>
    <svg id="grid-overlay" preserveAspectRatio="none"></svg>
  </div>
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

    function renderGrid(minX, minY, vw, vh, isLight) {
      var grid = document.getElementById('grid-overlay');
      grid.setAttribute('viewBox', minX + ' ' + minY + ' ' + vw + ' ' + vh);
      var strokeColor = isLight ? 'rgba(0,0,0,0.22)' : 'rgba(255,255,255,0.16)';
      var centerColor = isLight ? 'rgba(0,0,0,0.38)' : 'rgba(255,255,255,0.32)';
      var lines = [];
      var stepX = vw / 8;
      var stepY = vh / 8;
      for (var i = 1; i < 8; i++) {
        var x = minX + stepX * i;
        var y = minY + stepY * i;
        var cX = i === 4 ? centerColor : strokeColor;
        var cY = i === 4 ? centerColor : strokeColor;
        lines.push('<line x1="' + x + '" y1="' + minY + '" x2="' + x + '" y2="' + (minY + vh) + '" stroke="' + cX + '" stroke-width="0.6" vector-effect="non-scaling-stroke" />');
        lines.push('<line x1="' + minX + '" y1="' + y + '" x2="' + (minX + vw) + '" y2="' + y + '" stroke="' + cY + '" stroke-width="0.6" vector-effect="non-scaling-stroke" />');
      }
      grid.innerHTML = lines.join('');
    }

    window.__lastState = null;

    window.updateSvg = function(b64Svg, minX, minY, vw, vh, bgMode, showGrid) {
      window.__lastState = [b64Svg, minX, minY, vw, vh, bgMode, showGrid];
      document.body.className = 'bg-' + bgMode;
      sizeFrame(vw, vh);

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
            parsedSvg.setAttribute('viewBox', minX + ' ' + minY + ' ' + vw + ' ' + vh);
          }
          parsedSvg.removeAttribute('width');
          parsedSvg.removeAttribute('height');
          parsedSvg.setAttribute('preserveAspectRatio', 'xMidYMid meet');

          var stage = document.getElementById('svg-stage');
          stage.innerHTML = '';
          stage.appendChild(document.importNode(parsedSvg, true));
        }
      } catch (e) {
        // Conserva el último render válido ante SVG incompleto
      }

      var grid = document.getElementById('grid-overlay');
      if (showGrid) {
        renderGrid(minX, minY, vw, vh, bgMode === 'light');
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
