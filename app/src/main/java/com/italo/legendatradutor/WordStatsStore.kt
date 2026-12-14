package com.italo.legendatradutor

import android.content.Context
import com.italo.legendatradutor.core.AdaptiveDifficulty
import com.italo.legendatradutor.core.HintEngine
import com.italo.legendatradutor.core.HintPick
import com.italo.legendatradutor.core.Tokenizer
import com.italo.legendatradutor.core.WordStats

/**
 * O que o app aprendeu sobre cada palavra (vista, consultada, "já sei").
 * Fica na memória e é gravado a cada poucos segundos (a legenda passa muitas palavras por minuto).
 */
class WordStatsStore private constructor(private val appContext: Context) {

    companion object {
        @Volatile private var instance: WordStatsStore? = null
        fun get(context: Context): WordStatsStore = instance ?: synchronized(this) {
            instance ?: WordStatsStore(context.applicationContext).also { instance = it }
        }
    }

    private val sp = appContext.getSharedPreferences("wordstats", Context.MODE_PRIVATE)
    private val prefs = Prefs(appContext)
    private val cache = HashMap<String, WordStats>()
    private val dirty = HashSet<String>()
    private var lastFlush = 0L

    @Synchronized
    fun get(word: String): WordStats? {
        val key = Tokenizer.normalize(word)
        return cache[key] ?: AdaptiveDifficulty.decode(sp.getString(key, null))?.also { cache[key] = it }
    }

    @Synchronized
    private fun put(word: String, s: WordStats) {
        val key = Tokenizer.normalize(word)
        cache[key] = s; dirty += key
        if (System.currentTimeMillis() - lastFlush > 5000) flush()
    }

    /** Todas as palavras da frase "passaram" uma vez. */
    fun onSentenceSeen(sentence: String) {
        Tokenizer.words(sentence).map { Tokenizer.normalize(it.word) }.distinct().forEach { put(it, AdaptiveDifficulty.onSeen(get(it))) }
    }

    fun onLookup(word: String) = put(word, AdaptiveDifficulty.onLookup(get(word)))

    fun markKnown(word: String) = put(word, AdaptiveDifficulty.onKnown(get(word)))

    private var engine: HintEngine? = null

    /** Refeito só quando o nível muda (montar a lista a cada palavra seria caro). */
    @Synchronized
    private fun engine(): HintEngine {
        val level = prefs.learnerLevel
        return engine?.takeIf { it.level == level }
            ?: HintEngine(CommonWords.get(appContext), level).also { engine = it }
    }

    fun isHard(word: String): Boolean = engine().isHard(word, get(word))

    /** Dicas da frase no seu nível. [exclude]: palavras já explicadas (ex.: dentro de uma expressão). */
    fun hints(sentence: String, exclude: Set<String> = emptySet()): HintPick =
        engine().pick(sentence, exclude) { isHard(it) }

    @Synchronized
    fun flush() {
        if (dirty.isEmpty()) return
        val e = sp.edit()
        dirty.forEach { k -> cache[k]?.let { e.putString(k, AdaptiveDifficulty.encode(it)) } }
        e.apply()
        dirty.clear()
        lastFlush = System.currentTimeMillis()
    }
}
