package ru.sfedu.syntara.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.sfedu.syntara.MainActivity
import ru.sfedu.syntara.R
import ru.sfedu.syntara.data.local.SyntaraDatabase
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.local.entity.toDomain
import ru.sfedu.syntara.data.local.entity.toEntity
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine

/**
 * Interactive home-screen widget ("Слово дня") backed directly by Room & SM-2.
 * Supports cycling to the next word and marking the displayed word as known immediately.
 */
class WordOfDayWidgetProvider : AppWidgetProvider() {

    /**
     * Refreshes all active widget instances asynchronously with the current or next due word.
     */
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                renderWidgets(context, appWidgetManager, appWidgetIds, advance = false)
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * Processes widget button broadcasts to cycle words or mark the active word as mastered.
     */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_NEXT_WORD && action != ACTION_MARK_KNOWN) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, WordOfDayWidgetProvider::class.java))
                if (ids.isEmpty()) return@launch

                if (action == ACTION_MARK_KNOWN) {
                    val prefs = UserPreferencesStore(context)
                    val db = SyntaraDatabase.getInstance(context)
                    val currentId = prefs.getWidgetCardId()
                    if (currentId > 0L) {
                        val entity = db.wordCardDao().getCardById(currentId)
                        if (entity != null) {
                            val updated = SpacedRepetitionEngine.applyReview(entity.toDomain(), ReviewOutcome.MASTERED)
                            db.wordCardDao().updateCard(updated.toEntity())
                        }
                    }
                    renderWidgets(context, manager, ids, advance = true)
                } else {
                    renderWidgets(context, manager, ids, advance = true)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun renderWidgets(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        advance: Boolean
    ) {
        val db = SyntaraDatabase.getInstance(context)
        val prefs = UserPreferencesStore(context)
        val now = System.currentTimeMillis()
        val dueEntities = db.wordCardDao().getDueCards(now)
        val pool = if (dueEntities.isNotEmpty()) dueEntities else db.wordCardDao().getAllCards()

        if (pool.isEmpty()) {
            val emptyViews = RemoteViews(context.packageName, R.layout.widget_word_of_day).apply {
                setTextViewText(R.id.widget_word, "Синтара")
                setTextViewText(R.id.widget_transcription, "")
                setViewVisibility(R.id.widget_transcription, View.GONE)
                setTextViewText(R.id.widget_translation, "Откройте приложение, чтобы загрузить слова")
                setTextViewText(R.id.widget_example, "")
                setTextViewText(R.id.widget_level, "A1")
                setTextViewText(R.id.widget_due, "Повтор: 0")
                setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, "syntara://home"))
                setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, ACTION_NEXT_WORD, 101))
                setOnClickPendingIntent(R.id.widget_btn_known, actionPendingIntent(context, ACTION_NEXT_WORD, 102))
            }
            appWidgetIds.forEach { manager.updateAppWidget(it, emptyViews) }
            return
        }

        val currentId = prefs.getWidgetCardId()
        val currentIdx = pool.indexOfFirst { it.id == currentId }
        val chosen = when {
            advance && pool.size > 1 -> pool[(currentIdx + 1).mod(pool.size)]
            currentIdx >= 0 -> pool[currentIdx]
            else -> pool.first()
        }
        prefs.setWidgetCardId(chosen.id)

        val deepLinkUri = if (chosen.deckId > 0L) "syntara://deck/${chosen.deckId}" else "syntara://home"
        val views = RemoteViews(context.packageName, R.layout.widget_word_of_day).apply {
            setTextViewText(R.id.widget_word, chosen.english)
            if (chosen.transcription.isNotBlank()) {
                setViewVisibility(R.id.widget_transcription, View.VISIBLE)
                setTextViewText(R.id.widget_transcription, chosen.transcription)
            } else {
                setViewVisibility(R.id.widget_transcription, View.GONE)
            }
            setTextViewText(R.id.widget_translation, chosen.russian)
            setTextViewText(R.id.widget_example, chosen.exampleEn.ifBlank { chosen.exampleRu })
            setTextViewText(R.id.widget_level, chosen.cefrLevel.ifBlank { "A1" })
            setTextViewText(R.id.widget_due, "Повтор: ${dueEntities.size}")

            setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, deepLinkUri))
            setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, ACTION_NEXT_WORD, 201))
            setOnClickPendingIntent(R.id.widget_btn_known, actionPendingIntent(context, ACTION_MARK_KNOWN, 202))
        }
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
    }

    private fun openAppPendingIntent(context: Context, uriString: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(uriString)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            uriString.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WordOfDayWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_NEXT_WORD = "ru.sfedu.syntara.widget.ACTION_NEXT_WORD"
        const val ACTION_MARK_KNOWN = "ru.sfedu.syntara.widget.ACTION_MARK_KNOWN"

        /**
         * Broadcasts an update request to all active instances of [WordOfDayWidgetProvider].
         */
        fun requestUpdate(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, WordOfDayWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, WordOfDayWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
