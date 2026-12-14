package com.italo.legendatradutor

import android.content.Context
import com.italo.legendatradutor.core.Tokenizer
import com.italo.legendatradutor.core.VocabCodec
import com.italo.legendatradutor.core.VocabEntry
import java.io.File

/** Vocabulário salvo: uma entrada por palavra (guarda a frase do vídeo como contexto). */
class VocabStore(private val context: Context) {

    private val file = File(context.filesDir, "vocabulario.tsv")

    @Synchronized
    fun all(): List<VocabEntry> = if (file.exists()) VocabCodec.decodeAll(file.readText()) else emptyList()

    fun savedWords(): Set<String> = all().map { it.word }.toHashSet()

    fun find(word: String): VocabEntry? = all().firstOrNull { it.word == Tokenizer.normalize(word) }

    /** Salva (ou atualiza) a palavra, mantendo o progresso de revisão se ela já existia. */
    @Synchronized
    fun save(word: String, meaning: String, sentence: String, sentenceTranslation: String, lookups: Int = 1, source: String = ""): VocabEntry {
        val key = Tokenizer.normalize(word)
        val list = all()
        val old = list.firstOrNull { it.word == key }
        val entry = old?.copy(
            meaning = meaning.ifBlank { old.meaning },
            sentence = sentence.ifBlank { old.sentence },
            sentenceTranslation = sentenceTranslation.ifBlank { old.sentenceTranslation },
            lookups = maxOf(old.lookups, lookups),
            source = source.ifBlank { old.source },
        ) ?: VocabEntry(key, meaning, sentence, sentenceTranslation, System.currentTimeMillis(), lookups = lookups, source = source)
        write(list.filterNot { it.word == key } + entry)
        return entry
    }

    @Synchronized
    fun update(entry: VocabEntry) {
        write(all().map { if (it.word == entry.word) entry else it })
    }

    @Synchronized
    fun remove(entry: VocabEntry) = write(all().filterNot { it.word == entry.word })

    /**
     * Registra que você consultou a palavra. Na 3ª consulta ela é salva sozinha como "teimosa".
     * Devolve true se acabou de virar teimosa.
     */
    fun recordLookup(prefs: Prefs, word: String, meaning: String, sentence: String, translation: String, source: String = ""): Boolean {
        val key = Tokenizer.normalize(word)
        val count = prefs.incrementLookup(key)
        val existing = find(key)
        if (existing != null) {
            update(existing.copy(lookups = maxOf(existing.lookups, count)))
            return count == 3
        }
        if (count >= 3) {
            save(key, meaning, sentence, translation, lookups = count, source = source)
            return true
        }
        return false
    }

    /** Texto para importar no Anki: frente = palavra, verso = significado + frase. */
    fun exportForAnki(): String = all().joinToString("\n") {
        listOf(it.word, it.meaning, it.sentence, it.sentenceTranslation)
            .joinToString("\t") { field -> field.replace("\t", " ").replace("\n", " ") }
    }

    private fun write(list: List<VocabEntry>) = file.writeText(VocabCodec.encodeAll(list))
}
