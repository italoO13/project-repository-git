package com.italo.legendatradutor.core

/** O que aconteceu num dia. */
data class DayStats(
    val day: String,              // "2026-12-14"
    val secondsEnglish: Int = 0,  // tempo com conteúdo tocando e o botão ligado
    val sentencesSeen: Int = 0,   // frases novas que passaram pela tela
    val helpOpens: Int = 0,       // vezes que você abriu a tradução
)

data class WeekSummary(
    val minutesEnglish: Int,
    val minutesToday: Int,
    val sentencesSeen: Int,
    val helpOpens: Int,
    /** Fração de frases que passaram sem você pedir ajuda (0..1), ou null se não há dados. */
    val understoodWithoutHelp: Double?,
)

object StatsCalc {

    /**
     * Dias seguidos com pelo menos [minSeconds] em inglês, terminando hoje
     * (se hoje ainda não bateu a meta, conta a partir de ontem: a sequência não "quebra" antes do dia acabar).
     * [daysBack] = dias em ordem decrescente começando por hoje ("2026-12-14", "2026-12-13", ...).
     */
    fun streak(all: List<DayStats>, daysBack: List<String>, minSeconds: Int = 300): Int {
        val byDay = all.associateBy { it.day }
        var count = 0
        for ((i, d) in daysBack.withIndex()) {
            val ok = (byDay[d]?.secondsEnglish ?: 0) >= minSeconds
            if (ok) count++
            else if (i == 0) continue
            else break
        }
        return count
    }


    fun encode(all: List<DayStats>): String =
        all.joinToString("\n") { "${it.day}|${it.secondsEnglish}|${it.sentencesSeen}|${it.helpOpens}" }

    fun decode(text: String): List<DayStats> = text.lines().mapNotNull { line ->
        val p = line.split("|")
        if (p.size != 4) null else DayStats(
            p[0], p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0, p[3].toIntOrNull() ?: 0,
        )
    }

    /** Soma num dia (cria o dia se não existir) e guarda só os últimos [keepDays] dias. */
    fun add(all: List<DayStats>, day: String, seconds: Int = 0, sentences: Int = 0, opens: Int = 0, keepDays: Int = 60): List<DayStats> {
        val current = all.firstOrNull { it.day == day } ?: DayStats(day)
        val updated = current.copy(
            secondsEnglish = current.secondsEnglish + seconds,
            sentencesSeen = current.sentencesSeen + sentences,
            helpOpens = current.helpOpens + opens,
        )
        return (all.filterNot { it.day == day } + updated).sortedBy { it.day }.takeLast(keepDays)
    }

    /** [lastSevenDays] = os 7 dias (strings) da semana, terminando hoje. */
    fun week(all: List<DayStats>, lastSevenDays: List<String>, today: String): WeekSummary {
        val days = all.filter { it.day in lastSevenDays }
        val seen = days.sumOf { it.sentencesSeen }
        val opens = days.sumOf { it.helpOpens }
        val understood = if (seen == 0) null else (1.0 - opens.toDouble() / seen).coerceIn(0.0, 1.0)
        return WeekSummary(
            minutesEnglish = days.sumOf { it.secondsEnglish } / 60,
            minutesToday = (all.firstOrNull { it.day == today }?.secondsEnglish ?: 0) / 60,
            sentencesSeen = seen,
            helpOpens = opens,
            understoodWithoutHelp = understood,
        )
    }
}
