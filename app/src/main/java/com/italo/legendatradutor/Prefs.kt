package com.italo.legendatradutor

import android.content.Context
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.LearnerLevel
import com.italo.legendatradutor.core.StatsCalc
import com.italo.legendatradutor.core.SubtitleZone
import com.italo.legendatradutor.core.WeekSummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val lookupsSp = context.getSharedPreferences("lookups", Context.MODE_PRIVATE)

    /** Zona da legenda. Sem ajuste manual, em pé ela é calculada pelo formato da tela. */
    fun zone(landscape: Boolean, width: Int = 0, height: Int = 0): SubtitleZone {
        val key = if (landscape) "land" else "port"
        val default = if (landscape) SubtitleZone.DEFAULT_LANDSCAPE else SubtitleZone.portraitFor(width, height)
        val start = sp.getFloat("${key}_start", default.start)
        val end = sp.getFloat("${key}_end", default.end)
        return if (start in 0f..1f && end in 0f..1f && start < end) SubtitleZone(start, end) else default
    }

    fun setZone(landscape: Boolean, start: Float, end: Float) {
        val key = if (landscape) "land" else "port"
        sp.edit().putFloat("${key}_start", start).putFloat("${key}_end", end).apply()
    }

    fun resetZone(landscape: Boolean) {
        val key = if (landscape) "land" else "port"
        sp.edit().remove("${key}_start").remove("${key}_end").apply()
    }

    /** Lê a legenda o tempo todo (para "últimas frases" e tradução pronta antes do toque). */
    var continuousMemory: Boolean
        get() = sp.getBoolean("memory", true)
        set(value) = sp.edit().putBoolean("memory", value).apply()

    var helpLevel: HelpLevel
        get() = HelpLevel.fromName(sp.getString("help_level", null))
        set(value) = sp.edit().putString("help_level", value.name).apply()

    /** "Seu inglês": quantas dicas e quais. */
    var learnerLevel: LearnerLevel
        get() = LearnerLevel.fromName(sp.getString("learner_level", null))
        set(value) = sp.edit().putString("learner_level", value.name).apply()

    /** "Pausou, traduziu". */
    var autoOpenOnPause: Boolean
        get() = sp.getBoolean("auto_open_pause", true)
        set(value) = sp.edit().putBoolean("auto_open_pause", value).apply()

    /** Botão aparece só nos apps de vídeo/leitura. */
    var autoApps: Boolean
        get() = sp.getBoolean("auto_apps", true)
        set(value) = sp.edit().putBoolean("auto_apps", value).apply()

    /** Toque rápido: só um cartão com a tradução (⤢ Mais abre o painel completo). */
    var quickCard: Boolean
        get() = sp.getBoolean("quick_card", true)
        set(value) = sp.edit().putBoolean("quick_card", value).apply()

    /** Deslocamento da legenda dupla que você arrastou (0,0 = posição automática). */
    var dualOffsetX: Int
        get() = sp.getInt("dual_dx", 0)
        set(value) = sp.edit().putInt("dual_dx", value).apply()
    var dualOffsetY: Int
        get() = sp.getInt("dual_dy", 0)
        set(value) = sp.edit().putInt("dual_dy", value).apply()

    /** "Traduzir rápido" volta a tocar sozinho. */
    var autoResume: Boolean
        get() = sp.getBoolean("auto_resume", true)
        set(value) = sp.edit().putBoolean("auto_resume", value).apply()

    /** Tempo proporcional à frase (true) ou fixo. */
    var autoResumeProportional: Boolean
        get() = sp.getBoolean("auto_resume_prop", true)
        set(value) = sp.edit().putBoolean("auto_resume_prop", value).apply()

    var autoResumeSeconds: Int
        get() = sp.getInt("auto_resume_secs", 5)
        set(value) = sp.edit().putInt("auto_resume_secs", value).apply()

    /** Versão completa: segurar volume − abre a tradução. */
    var volumeShortcut: Boolean
        get() = sp.getBoolean("volume_shortcut", true)
        set(value) = sp.edit().putBoolean("volume_shortcut", value).apply()

    var discreetBubble: Boolean
        get() = sp.getBoolean("discreet", true)
        set(value) = sp.edit().putBoolean("discreet", value).apply()

    var allowMobileModel: Boolean
        get() = sp.getBoolean("mobile_model", false)
        set(value) = sp.edit().putBoolean("mobile_model", value).apply()

    var dailyReview: Boolean
        get() = sp.getBoolean("daily_review", true)
        set(value) = sp.edit().putBoolean("daily_review", value).apply()

    var reviewHour: Int
        get() = sp.getInt("review_hour", 21)
        set(value) = sp.edit().putInt("review_hour", value).apply()

    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(value) = sp.edit().putInt("bubble_x", value).apply()

    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(value) = sp.edit().putInt("bubble_y", value).apply()

    // ---- fila da revisão por notificação ----
    var reviewQueue: List<String>
        get() = sp.getString("review_queue", "")!!.split("\n").filter { it.isNotEmpty() }
        set(value) = sp.edit().putString("review_queue", value.joinToString("\n")).apply()

    // ---- consultas de palavras (para "palavras teimosas") ----
    fun incrementLookup(word: String): Int {
        val n = lookupsSp.getInt(word, 0) + 1
        lookupsSp.edit().putInt(word, n).apply()
        return n
    }

    fun lookups(word: String): Int = lookupsSp.getInt(word, 0)

    // ---- estatísticas ----
    @Synchronized
    fun addStats(seconds: Int = 0, sentences: Int = 0, opens: Int = 0) {
        val all = StatsCalc.decode(sp.getString("stats", "")!!)
        val updated = StatsCalc.add(all, today(), seconds, sentences, opens)
        sp.edit().putString("stats", StatsCalc.encode(updated)).apply()
    }

    fun week(): WeekSummary {
        val all = StatsCalc.decode(sp.getString("stats", "")!!)
        val days = (6 downTo 0).map { back ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -back) }
            DAY_FORMAT.get()!!.format(c.time)
        }
        return StatsCalc.week(all, days, today())
    }

    /** Dias seguidos com 5+ minutos em inglês. */
    fun streak(): Int {
        val all = StatsCalc.decode(sp.getString("stats", "")!!)
        val days = (0 until 400).map { back ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -back) }
            DAY_FORMAT.get()!!.format(c.time)
        }
        return StatsCalc.streak(all, days)
    }

    private fun today(): String = DAY_FORMAT.get()!!.format(Date())

    companion object {
        private val DAY_FORMAT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    }
}
