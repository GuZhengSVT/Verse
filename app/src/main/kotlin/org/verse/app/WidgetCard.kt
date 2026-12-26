package org.verse.app


import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt
import org.verse.app.ui.VerseColors
import org.verse.app.ui.VerseTypography
import org.verse.library.pack.PackPoem

/** Only rasterize the poem. Launcher TextViews cannot load private fonts from the app. */
internal class WidgetCard(
    private val context: Context,
    private val prefs: Prefs,
    private val large: Boolean,
    private val date: String,
    private val poem: PackPoem?,
    fonts: FontStore,
) {
    private val metrics = context.resources.displayMetrics
    private val config = context.resources.configuration
    private val chinese = poem?.let { VerseTypography.isChinese(it.lang) } ?: (config.locales[0].language == "zh")
    private val excerpt = poem?.lines?.asSequence()?.filter { it.isNotBlank() }
        ?.take(if (large) 8 else 2)?.joinToString("\n") { it.trim() }?.take(1024)
        ?.ifBlank { null } ?: context.getString(R.string.widget_empty_body)
    private val credit = when {
        poem == null -> context.getString(R.string.app_name)
        chinese -> listOfNotNull(poem.era.takeIf { large }, poem.author).joinToString(" · ") + "《${poem.title}》"
        else -> "${poem.author} · ${poem.title}"
    }
    private val typeface = runCatching {
        val key = if (chinese) prefs.zhFont else prefs.enFont
        val fallback = if (chinese) fonts.fonts.value.fallbackFile(key) else null
        fonts.file(key)?.let { it.withPoemFallback(fallback) ?: Typeface.Builder(it).build() }
    }.getOrNull() ?: Typeface.SERIF

    @Suppress("DEPRECATION")
    fun views(options: Bundle): RemoteViews {
        // On foldables and rotating hosts only keep the two most different widths in memory.
        if (Build.VERSION.SDK_INT >= 31) {
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                .orEmpty().filter { it.width > 0 && it.height > 0 }.sortedBy { it.width }
            if (sizes.size > 1 && sizes.first() != sizes.last()) {
                return RemoteViews(listOf(sizes.first(), sizes.last()).associateWith { render(it) })
            }
            if (sizes.isNotEmpty()) return render(sizes.first())
        }
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: if (large) 300 else 148
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
        return render(SizeF(width.toFloat(), height.toFloat()))
    }

    private fun render(size: SizeF): RemoteViews {
        val wide = size.width >= 220
        val side = if (wide) 21 else 13
        val edge = if (size.height >= 145) 15 else 10
        val width = (size.width - side * 2).coerceAtLeast(60f)
        val height = (size.height - edge * 2 - 30 * config.fontScale - 10).coerceAtLeast(26f)
        val text = if (!wide && chinese) compactCouplet(excerpt) else excerpt
        val (bitmap, description) = typeset(text, width, height)
        val signature = if (!wide && poem != null && (!chinese || credit.length > 10)) poem.author else credit
        val light = prefs.palette.light
        val night = prefs.palette.night
        val dark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val fixed = if (prefs.inkDisplay) org.verse.app.ui.InkColors else when (prefs.appearance) {
            Appearance.LIGHT -> light
            Appearance.DARK -> night
            Appearance.SYSTEM -> prefs.palette.colors(dark)
        }
        return RemoteViews(context.packageName, R.layout.widget_card).apply {
            fun tint(id: Int, color: (VerseColors) -> Color) {
                val method = if (id == R.id.widget_date) "setTextColor" else "setColorFilter"
                if (!prefs.inkDisplay && Build.VERSION.SDK_INT >= 31 && prefs.appearance == Appearance.SYSTEM) {
                    setColorInt(id, method, color(light).toArgb(), color(night).toArgb())
                } else {
                    setInt(id, method, color(fixed).toArgb())
                }
            }
            tint(R.id.widget_paper) { it.paper }
            tint(R.id.widget_sun) { it.accent }
            tint(R.id.widget_scene) { it.accent }
            tint(R.id.widget_body) { it.ink }
            tint(R.id.widget_date) { it.accent }
            tint(R.id.widget_meta) { it.secondaryLabel }
            val x = (side * metrics.density).roundToInt()
            val y = (edge * metrics.density).roundToInt()
            setViewPadding(R.id.widget_content, x, y, x, y)
            val showSun = width >= 60 * config.fontScale + 56
            setViewVisibility(R.id.widget_sun, if (showSun) View.VISIBLE else View.GONE)
            setTextViewText(R.id.widget_date, date)
            setImageViewBitmap(R.id.widget_body, bitmap)
            setContentDescription(R.id.widget_body, description)
            setImageViewBitmap(R.id.widget_meta, typesetCredit("—  $signature", width))
            setContentDescription(R.id.widget_meta, credit)
        }
    }

    private fun typesetCredit(text: String, width: Float): Bitmap {
        val scale = minOf(metrics.density, 1400f / width)
        val pixels = (width * scale).roundToInt().coerceAtLeast(1)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).also {
            it.typeface = if (poem == null) Typeface.DEFAULT else typeface
            it.textSize = 12f * scale * config.fontScale.coerceIn(0.9f, 1.4f)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, pixels)
            .setMaxLines(1).setIncludePad(false).setEllipsize(TextUtils.TruncateAt.END).build()
        return Bitmap.createBitmap(pixels, layout.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
            layout.draw(Canvas(it))
        }
    }

    private fun typeset(text: String, width: Float, height: Float): Pair<Bitmap, String> {
        // Limit the combined RemoteViews bitmap budget even for a full-screen tablet widget.
        val scale = minOf(metrics.density, 1400f / width, 900f / height)
        val pixels = (width * scale).roundToInt().coerceAtLeast(1)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).also {
            it.typeface = typeface
            it.fontFeatureSettings = if (chinese) "chws" else "liga, kern"
        }
        val factor = config.fontScale.coerceIn(0.9f, 1.4f)
        val start = if (large) 20 else 18
        val compact = chinese && width < 220 && text.lines().let { it.size == 2 && it.all { line -> line.length <= 8 } }
        fun layout(content: String, lines: Int): StaticLayout =
            StaticLayout.Builder.obtain(content, 0, content.length, paint, pixels)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(paint.textSize * 0.30f, 1f)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

        // Prefer complete lines at a comfortable size over a squeezed block of tiny type.
        val maxHeight = height * scale
        var visible = text
        var result: StaticLayout
        var size = start
        while (true) {
            paint.textSize = size * scale * factor
            if (compact && size > 13 && text.lines().any { paint.measureText(it) > pixels }) {
                size--
                continue
            }
            val trial = layout(text, 12)
            val count = (trial.lineCount downTo 1).firstOrNull { trial.getLineBottom(it - 1) <= maxHeight } ?: 1
            if (count == trial.lineCount && trial.getEllipsisCount(count - 1) == 0) {
                result = trial
                break
            }
            if (size <= 14 || count >= (if (large) 4 else 2)) {
                val last = count - 1
                val end = if (trial.getEllipsisCount(last) == 0) trial.getLineEnd(last)
                    else trial.getLineStart(last) + trial.getEllipsisStart(last)
                val prefix = text.take(end)
                val complete = prefix.substringBeforeLast('\n', "").trimEnd()
                if (complete.isNotBlank()) {
                    visible = complete
                    result = layout(complete, count)
                } else {
                    result = layout(text, count)
                    visible = prefix.trimEnd()
                }
                break
            }
            size--
        }
        return Bitmap.createBitmap(pixels, result.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
            result.draw(Canvas(it))
        } to visible
    }
}

/** Break five- and seven-character verse at the caesura on narrow cards. */
internal fun compactCouplet(text: String): String {
    val line = text.substringBefore('\n')
    val comma = line.indexOfFirst { it == '，' || it == '；' }
    return if (comma in 5..7 && line.length == (comma + 1) * 2 && line.last() in "。！？；") {
        line.take(comma + 1) + "\n" + line.drop(comma + 1)
    } else text
}
