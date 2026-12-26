package org.verse.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.verse.library.dailyPoem

const val EXTRA_OPEN_POEM_ID = "org.verse.app.EXTRA_OPEN_POEM_ID"

class VerseQuoteWidgetProvider : VerseWidgetProvider(false)
class VersePoemWidgetProvider : VerseWidgetProvider(true)

abstract class VerseWidgetProvider(private val large: Boolean) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        WidgetUpdater.updateWidgetsAsync(context, appWidgetManager, appWidgetIds, large) { pending.finish() }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle,
    ) = onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
}

object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updates = Mutex()

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val quoteIds = manager.getAppWidgetIds(ComponentName(context, VerseQuoteWidgetProvider::class.java))
        if (quoteIds.isNotEmpty()) updateWidgetsAsync(context, manager, quoteIds, isLarge = false)
        val poemIds = manager.getAppWidgetIds(ComponentName(context, VersePoemWidgetProvider::class.java))
        if (poemIds.isNotEmpty()) updateWidgetsAsync(context, manager, poemIds, isLarge = true)
    }

    internal fun updateWidgetsAsync(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
        isLarge: Boolean,
        onDone: () -> Unit = {},
    ) {
        scope.launch {
            try {
                updates.withLock {
                    val app = context.applicationContext as VerseApplication
                    val date = LocalDate.now()
                    val enabled = app.library.packs().first().filter { it.enabled }.mapTo(HashSet()) { it.manifest.packId }
                    val summary = app.library.dailyPoem(date, app.prefs.dailySalt, enabled)
                    val poem = summary?.let { app.library.read(it.id)?.poem }
                    val card = WidgetCard(
                        AppLocales.wrap(app), app.prefs.prefs.value, isLarge,
                        date.format(DateTimeFormatter.ofPattern("MM  /  dd")), poem, app.fonts,
                    )
                    val intent = Intent(app, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        if (summary != null && poem != null) putExtra(EXTRA_OPEN_POEM_ID, summary.id)
                    }
                    val click = PendingIntent.getActivity(
                        app, if (isLarge) 402 else 202, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    for (id in widgetIds) {
                        val views = card.views(manager.getAppWidgetOptions(id))
                        views.setOnClickPendingIntent(R.id.widget_root, click)
                        manager.updateAppWidget(id, views)
                    }
                }
            } catch (e: Exception) {
                Log.w("VerseWidgets", "Keeping previous widget snapshot", e)
            } finally {
                onDone()
            }
        }
    }
}
