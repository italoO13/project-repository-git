package com.italo.legendatradutor

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.italo.legendatradutor.core.ReviewScheduler
import java.util.Calendar

/**
 * Revisão de 1 minuto pela notificação: 5 palavras do que você assistiu, uma por vez,
 * respondidas ali mesmo ("Ver resposta" → "Sabia" / "Errei").
 */
object ReviewNotifier {

    const val ACTION_DAILY = "com.italo.legendatradutor.REVIEW_DAILY"
    const val ACTION_SHOW = "com.italo.legendatradutor.REVIEW_SHOW"
    const val ACTION_KNEW = "com.italo.legendatradutor.REVIEW_KNEW"
    const val ACTION_MISSED = "com.italo.legendatradutor.REVIEW_MISSED"
    const val NOTIFICATION_ID = 21
    private const val CHANNEL = "revisao"

    fun schedule(context: Context) {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, ACTION_DAILY, 100)
        am.cancel(pi)
        if (!prefs.dailyReview) return
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, prefs.reviewHour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
    }

    /** Começa uma rodada. Devolve quantas palavras entraram (0 = nada para revisar). */
    fun startSession(context: Context): Int {
        val picked = ReviewScheduler.pick(VocabStore(context).all(), System.currentTimeMillis())
        Prefs(context).reviewQueue = picked.map { it.word }
        if (picked.isEmpty()) return 0
        showFront(context)
        return picked.size
    }

    fun handle(context: Context, action: String?) {
        val prefs = Prefs(context)
        when (action) {
            ACTION_DAILY -> {
                startSession(context)
                remindStreak(context)
                WordWidget.refresh(context)
            }
            ACTION_SHOW -> showBack(context)
            ACTION_KNEW, ACTION_MISSED -> {
                val queue = prefs.reviewQueue
                val word = queue.firstOrNull() ?: return
                val store = VocabStore(context)
                store.find(word)?.let { store.update(ReviewScheduler.answer(it, action == ACTION_KNEW, System.currentTimeMillis())) }
                prefs.reviewQueue = queue.drop(1)
                if (prefs.reviewQueue.isEmpty()) finish(context) else showFront(context)
            }
        }
    }

    /** Só avisa se hoje ainda não teve 5 minutos de inglês. */
    fun remindStreak(context: Context) {
        val prefs = Prefs(context)
        val today = prefs.week().minutesToday
        if (today >= 5) return
        val streak = prefs.streak()
        val n = base(context)
            .setContentTitle(if (streak > 0) "🔥 Sequência de $streak dia(s)" else "5 minutinhos de inglês hoje?")
            .setContentText("Faltam ${5 - today} min. Um vídeo curto ou uma música em inglês já conta.")
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(STREAK_ID, n)
    }

    const val STREAK_ID = 22
    const val EPISODE_ID = 23

    /** Fim de um vídeo/episódio com palavras salvas: revisar só elas. */
    fun episodeDone(context: Context, source: String, count: Int) {
        val open = PendingIntent.getActivity(context, 201,
            Intent(context, ReviewActivity::class.java).putExtra(ReviewActivity.EXTRA_SOURCE, source).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = base(context)
            .setContentTitle("Revisar “$source”?")
            .setContentText("Você salvou $count palavras nesse vídeo. 1 minuto de revisão?")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(EPISODE_ID, n)
    }

    private fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Revisão diária", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun base(context: Context): Notification.Builder {
        channel(context)
        val open = PendingIntent.getActivity(context, 200, Intent(context, ReviewActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
    }

    private fun showFront(context: Context) {
        val queue = Prefs(context).reviewQueue
        val entry = queue.firstOrNull()?.let { VocabStore(context).find(it) } ?: return finish(context)
        val n = base(context)
            .setContentTitle("Revisão de 1 minuto (${queue.size} restantes)")
            .setContentText("O que é “${entry.word}”?")
            .setStyle(Notification.BigTextStyle().bigText("O que é “${entry.word}”?\n\n“${entry.sentence}”"))
            .addAction(Notification.Action.Builder(null, "Ver resposta", pending(context, ACTION_SHOW, 101)).build())
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
    }

    private fun showBack(context: Context) {
        val queue = Prefs(context).reviewQueue
        val entry = queue.firstOrNull()?.let { VocabStore(context).find(it) } ?: return finish(context)
        val n = base(context)
            .setContentTitle("${entry.word} = ${entry.meaning}")
            .setContentText(entry.sentenceTranslation)
            .setStyle(Notification.BigTextStyle().bigText("${entry.word} = ${entry.meaning}\n\n“${entry.sentence}”\n${entry.sentenceTranslation}"))
            .addAction(Notification.Action.Builder(null, "✓ Sabia", pending(context, ACTION_KNEW, 102)).build())
            .addAction(Notification.Action.Builder(null, "✗ Errei", pending(context, ACTION_MISSED, 103)).build())
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
    }

    private fun finish(context: Context) {
        val n = base(context)
            .setContentTitle("Revisão feita ✓")
            .setContentText("Volte amanhã. O que você assistir hoje vira a revisão de amanhã.")
            .setAutoCancel(true)
            .setTimeoutAfter(8000)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
    }

    private fun pending(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, ReviewReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ReviewNotifier.handle(context, intent.action)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReviewNotifier.schedule(context)
    }
}
