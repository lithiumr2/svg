package com.lithiumr2.svgeditor.editor

enum class CanvasBackground(val id: String, val label: String) {
    DARK("dark", "#141414"),
    MID("mid", "#2a2a2a"),
    LIGHT("light", "#dcdcdc"),
    CHECKER("checker", "Grid");

    fun next(): CanvasBackground {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

object SvgHtmlTemplate {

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
    max-width: calc(100% - 56px);
    max-height: calc(100% - 44px);
    border: 1px dashed #666666;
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
  #svg-stage > svg {
    width: 100%;
    height: 100%;
    display: block;
  }
  #grid-overlay {
    position: absolute;
    inset: 0;
    pointer-events: none;
    display: none;
  }
  #grid-overlay.visible {
    display: block;
  }
  #micro-wrap {
    position: fixed;
    right: 54px;
    bottom: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    border: 1px solid #333333;
    border-radius: 3px;
    background: rgba(20, 20, 20, 0.9);
    padding: 3px;
    pointer-events: none;
  }
  body.bg-light #micro-wrap {
    background: rgba(220, 220, 220, 0.92);
    border-color: #999999;
  }
  #micro-stage {
    display: flex;
    align-items: center;
    justify-content: center;
  }
  #micro-stage > svg {
    width: 100%;
    height: 100%;
    display: block;
  }
</style>
</head>
<body class="bg-dark">
  <div id="frame-wrap">
    <div id="svg-stage"></div>
    <svg id="grid-overlay" preserveAspectRatio="none"></svg>
  </div>
  <div id="micro-wrap"><div id="micro-stage"></div></div>
  <script>
    function decodeUtf8Base64(b64) {
      var bin = atob(b64);
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) {
        bytes[i] = bin.charCodeAt(i);
      }
      return new TextDecoder('utf-8').decode(bytes);
    }

    function sizeFrame(vw, vh) {
      var wrap = document.getElementById('frame-wrap');
      var maxW = Math.max(48, window.innerWidth - 56);
      var maxH = Math.max(48, window.innerHeight - 44);
      var ratio = vw / vh;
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

    window.updateSvg = function(b64Svg, minX, minY, vw, vh, bgMode, showGrid, microSizePx) {
      window.__lastState = [b64Svg, minX, minY, vw, vh, bgMode, showGrid, microSizePx];
      document.body.className = 'bg-' + bgMode;
      sizeFrame(vw, vh);

      var micro = document.getElementById('micro-stage');
      var sz = microSizePx || 24;
      micro.style.width = sz + 'px';
      micro.style.height = sz + 'px';

      var svgText = decodeUtf8Base64(b64Svg);
      var parser = new DOMParser();
      var doc = parser.parseFromString(svgText, 'image/svg+xml');
      var parsedSvg = doc.documentElement;
      if (parsedSvg && parsedSvg.nodeName.toLowerCase() === 'svg') {
        parsedSvg.setAttribute('preserveAspectRatio', 'xMidYMid meet');
        if (!parsedSvg.getAttribute('viewBox')) {
          parsedSvg.setAttribute('viewBox', minX + ' ' + minY + ' ' + vw + ' ' + vh);
        }
        var stage = document.getElementById('svg-stage');
        stage.innerHTML = '';
        stage.appendChild(document.importNode(parsedSvg, true));

        micro.innerHTML = '';
        micro.appendChild(document.importNode(parsedSvg, true));
      }

      var grid = document.getElementById('grid-overlay');
      if (showGrid) {
        renderGrid(minX, minY, vw, vh, bgMode === 'light');
        grid.classList.add('visible');
      } else {
        grid.classList.remove('visible');
      }
    };

    window.addEventListener('resize', function() {
      if (window.__lastState) {
        var s = window.__lastState;
        sizeFrame(s[3], s[4]);
      }
    });
  </script>
</body>
</html>
    """.trimIndent()
}
