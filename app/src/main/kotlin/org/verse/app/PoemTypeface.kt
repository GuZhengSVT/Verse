package org.verse.app

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File

// Supplement limited character sets with an imported face, without rewriting the text.
internal fun fallbackNames(primary: String?): List<String> = when (primary) {
    null, "思源宋体 CN.otf", "Noto Sans SC 黑体.ttf" -> emptyList()
    "站酷小薇体.ttf", "霞鹜文楷轻便版.ttf" -> listOf("思源宋体 CN.otf")
    else -> listOf("霞鹜文楷轻便版.ttf", "思源宋体 CN.otf")
}

internal fun List<LocalFont>.fallbackFile(primary: String?): File? =
    fallbackNames(primary).firstNotNullOfOrNull { name -> firstOrNull { it.name == name }?.file }

internal fun File.withPoemFallback(fallback: File?): Typeface? {
    if (Build.VERSION.SDK_INT < 29 || fallback == null || !fallback.isFile) return null
    return runCatching { combinedTypeface(this, fallback) }.getOrNull()
}

@RequiresApi(29)
private fun combinedTypeface(primary: File, secondary: File): Typeface {
    fun family(file: File) = FontFamily.Builder(Font.Builder(file).build()).build()
    return Typeface.CustomFallbackBuilder(family(primary))
        .addCustomFallback(family(secondary))
        .setSystemFallback("serif")
        .build()
}
