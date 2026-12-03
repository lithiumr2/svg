package com.lithiumr2.svgeditor.editor

object SvgTemplates {
    const val DEFAULT_FILE_NAME = "untitled.svg"

    val STARTER_TEMPLATE = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" width="32" height="32" fill="none">
  <rect x="3" y="3" width="26" height="26" rx="2" stroke="#e0e0e0" stroke-width="1.5" />
  <circle cx="16" cy="16" r="7" stroke="#ffffff" stroke-width="1.5" />
  <path d="M16 5 V9 M16 23 V27 M5 16 H9 M23 16 H27" stroke="#999999" stroke-width="1.5" stroke-linecap="round" />
</svg>
    """.trimIndent()

    val BLANK_TEMPLATE = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" fill="none">
  <path d="" stroke="#ffffff" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
</svg>
    """.trimIndent()
}
