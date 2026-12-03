# SVG Editor

Minimalist, strict-grayscale Android & Web mini-IDE dedicated exclusively to writing and live-previewing SVG files, inspired by the Godot 4 script editor and powered by a C++17 NDK/JNI core.

## Key Capabilities

- **Project Workspace & Multi-Tab Editing**: Persistent Android Storage Access Framework (`OpenDocumentTree`) folder explorer drawer, multi-file tabs with independent Undo/Redo history, and 500 ms + `ON_PAUSE` autosave.
- **Full-Scale Live Preview**: Flicker-free in-memory HTML `WebView` renderer that scales any SVG to fill the `viewBox` frame proportionally (even explicit `32×32` icons), with canvas background switcher, `viewBox` grid overlay, and last-valid-render retention.
- **Godot-4-Inspired Code Editor**: Sober desaturated syntax highlighting on `#141414`, code folding (`#region`/`#endregion` and multi-line tags) with gutter fold arrows, floating cursor-anchored contextual autocomplete, bottom `(Line, Col)` error/status bar, and keyboard touch bar (`Undo`, `Redo`, `Cut`, `Copy`, `Paste`, `Tab`, `#region`, SVG tags).
- **C++17 NDK/JNI Engine (`svgengine`)**: Performs UTF-8 `(line, col)` XML diagnostics, `viewBox` extraction, layer outline extraction, fold-region detection, and formatting/minification natively.

## Repository Structure

```text
.
├── .github/workflows/android-build.yml   # CI workflow compiling Debug APK (NDK 27 + CMake 3.22.1)
├── android/                              # Native Android app (Kotlin + Jetpack Compose + C++17 JNI)
│   ├── app/src/main/
│   │   ├── cpp/
│   │   │   ├── CMakeLists.txt
│   │   │   └── svg_native_engine.cpp     # Native XML validator, folds, outline & formatter
│   │   ├── java/com/lithiumr2/svgeditor/
│   │   │   ├── MainActivity.kt
│   │   │   ├── editor/
│   │   │   │   ├── CodeFoldingTransformation.kt
│   │   │   │   ├── ProjectWorkspace.kt
│   │   │   │   ├── SvgAutocomplete.kt
│   │   │   │   ├── SvgHtmlTemplate.kt
│   │   │   │   ├── SvgNativeBridge.kt
│   │   │   │   ├── SvgSyntaxHighlighter.kt
│   │   │   │   ├── SvgTabDocument.kt
│   │   │   │   ├── SvgTemplates.kt
│   │   │   │   └── SvgValidator.kt
│   │   │   └── ui/
│   │   │       ├── SvgEditorScreen.kt
│   │   │       ├── components/
│   │   │       │   ├── EditorTabsBar.kt
│   │   │       │   ├── Icons.kt
│   │   │       │   ├── LayersSheet.kt
│   │   │       │   ├── NewTemplateDialog.kt
│   │   │       │   ├── ProjectDrawerContent.kt
│   │   │       │   ├── ShortcutKeyboardBar.kt
│   │   │       │   ├── SvgCodeEditor.kt
│   │   │       │   ├── SvgPreviewPane.kt
│   │   │       │   └── TopToolbar.kt
│   │   │       └── theme/Theme.kt
│   │   └── res/values/
│   └── build.gradle.kts
└── src/                                  # Interactive live Web preview of SVG Editor
```

## CI Build

On every push to `main`, `.github/workflows/android-build.yml` compiles `android` using JDK 17, NDK `27.0.12077973`, CMake `3.22.1`, and Gradle `8.10.2`, uploading `svg-editor-debug-apk` as a downloadable artifact.
