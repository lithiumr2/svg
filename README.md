# SVG Editor

Minimalist, strict-grayscale Android & Web code editor dedicated exclusively to writing and live-previewing SVG files.

## Repository Structure

```text
.
├── .github/workflows/android-build.yml   # CI workflow compiling Debug APK on push to main
├── android/                              # Native Android app (Kotlin + Jetpack Compose + WebView)
│   ├── app/src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/lithiumr2/svgeditor/
│   │   │   ├── MainActivity.kt
│   │   │   ├── editor/
│   │   │   │   ├── SvgHtmlTemplate.kt    # In-memory HTML shell for flicker-free SVG rendering
│   │   │   │   ├── SvgSyntaxHighlighter.kt
│   │   │   │   ├── SvgTemplates.kt
│   │   │   │   └── SvgValidator.kt       # Resilient XmlPullParser validator
│   │   │   └── ui/
│   │   │       ├── SvgEditorScreen.kt
│   │   │       ├── components/
│   │   │       │   ├── Icons.kt
│   │   │       │   ├── ShortcutKeyboardBar.kt
│   │   │       │   ├── SvgCodeEditor.kt
│   │   │       │   ├── SvgPreviewPane.kt
│   │   │       │   └── TopToolbar.kt
│   │   │       └── theme/Theme.kt
│   │   └── res/values/
│   ├── build.gradle.kts
│   ├── gradle.properties
│   └── settings.gradle.kts
└── src/                                  # Interactive live Web preview of SVG Editor
```

## GitHub Setup & CI Build

1. Initialize and push to `https://github.com/lithiumr2/svg.git` (never commit personal access tokens inside repository files; pass your PAT via credential helper or `GIT_ASKPASS` when pushing):

```bash
git init -b main
git add .
git commit -m "feat: initial SVG Editor Android project and GitHub Actions CI"
git remote add origin https://github.com/lithiumr2/svg.git
git push -u origin main
```

2. On every push to `main`, `.github/workflows/android-build.yml` compiles `android` using JDK 17 + Gradle 8.10.2 and uploads `svg-editor-debug-apk` as a downloadable artifact.
