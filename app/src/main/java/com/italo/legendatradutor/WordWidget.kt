package com.italo.legendatradutor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.italo.legendatradutor.core.WordOfTheMoment

/** Widget "palavra do momento" na tela inicial: uma palavra do SEU vocabulário, trocando a cada 30 min. */
class WordWidget : AppWidgetProvider() {

    companion object {
        /** Atualiza todos os widgets (depois de salvar palavra, revisar etc.). */
        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, WordWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { mgr.updateAppWidget(it, views(context)) }
        }

        /** O que o widget mostra agora (público para testes). */
        fun content(context: Context): Triple<String, String, String> {
            val e = WordOfTheMoment.pick(VocabStore(context).all(), System.currentTimeMillis())
                ?: return Triple("Legenda EN", "Salve palavras no painel", "Elas aparecem aqui para você revisar sem esforço.")
            return Triple(e.word, e.meaning, "“${e.sentence}”")
        }

        fun views(context: Context): RemoteViews {
            val (word, meaning, sentence) = content(context)
            return RemoteViews(context.packageName, R.layout.widget_word).apply {
                setTextViewText(R.id.widget_word, word)
                setTextViewText(R.id.widget_meaning, meaning)
                setTextViewText(R.id.widget_sentence, sentence)
                setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                    context, 300, Intent(context, ReviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ))
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }
}
