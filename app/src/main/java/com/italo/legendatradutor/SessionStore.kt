package com.italo.legendatradutor

import android.content.Context
import com.italo.legendatradutor.core.SeenSentence
import com.italo.legendatradutor.core.SessionLog
import java.io.File

/** Guarda as frases que passaram pela tela (para "O que eu assisti" e as "3 perguntas"). */
class SessionStore(context: Context) {
    private val file = File(context.filesDir, "sessao.txt")

    @Synchronized
    fun all(): List<SeenSentence> = if (file.exists()) SessionLog.decode(file.readText()) else emptyList()

    @Synchronized
    fun add(text: String, at: Long = System.currentTimeMillis()) {
        file.writeText(SessionLog.encode(SessionLog.append(all(), SeenSentence(at, text))))
    }

    fun lastSessionTranscript(): String = SessionLog.transcript(SessionLog.lastSession(all()))

    @Synchronized
    fun clear() { file.delete() }
}
