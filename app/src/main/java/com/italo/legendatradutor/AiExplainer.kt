package com.italo.legendatradutor

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Explicação com IA rodando no próprio celular (Gemma 4 E2B, ~2,6 GB, sem internet e sem API paga).
 * O modelo é carregado na primeira pergunta (pode levar uns 10 a 20 segundos) e fica na memória
 * enquanto o botão flutuante estiver ligado.
 */
class AiExplainer(private val context: Context) {

    companion object {
        const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        const val MODEL_FILE = "gemma-4-E2B-it.litertlm"

        fun modelFile(context: Context): File = File(context.getExternalFilesDir("models"), MODEL_FILE)

        /** Considera pronto só se o arquivo tiver tamanho plausível (download completo). */
        fun isModelReady(context: Context): Boolean = modelFile(context).let { it.exists() && it.length() > 1_000_000_000L }

        private const val SYSTEM = "Você é um professor de inglês paciente para um brasileiro iniciante. " +
            "Responda sempre em português do Brasil, de forma curta e simples, sem enrolação."
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var job: Job? = null

    fun explain(
        sentence: String,
        focusWord: String?,
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
        onDone: (error: String?) -> Unit,
    ) {
        job?.cancel()
        job = scope.launch {
            try {
                if (!isModelReady(context)) {
                    post { onDone("Baixe o modelo de IA na tela inicial do app primeiro.") }
                    return@launch
                }
                val e = mutex.withLock { engine ?: load { msg -> post { onStatus(msg) } }.also { engine = it } }
                post { onStatus("Pensando…") }
                val prompt = buildString {
                    append("Frase de um vídeo em inglês: \"").append(sentence).append("\"\n")
                    if (!focusWord.isNullOrBlank()) append("Palavra que eu não entendi: \"").append(focusWord).append("\"\n")
                    append("Explique em até 5 linhas: 1) o sentido da frase no contexto; ")
                    append("2) se houver gíria, phrasal verb ou expressão, o que significa e um exemplo curto; ")
                    if (!focusWord.isNullOrBlank()) append("3) o significado da palavra nesse contexto.")
                }
                var error: String? = null
                e.createConversation(ConversationConfig(systemInstruction = Contents.of(SYSTEM))).use { conversation ->
                    conversation.sendMessageAsync(prompt)
                        .catch { err -> error = "Erro na IA: ${err.message}" }
                        .collect { piece ->
                            val text = piece.toString()
                            post { onChunk(text) }
                        }
                }
                val finalError = error
                post { onDone(finalError) }
            } catch (t: Throwable) {
                post { onDone("Erro na IA: ${t.message ?: t.javaClass.simpleName}") }
            }
        }
    }

    private suspend fun load(status: suspend (String) -> Unit): Engine {
        val path = modelFile(context).absolutePath
        status("Carregando a IA (só na primeira vez, ~15 s)…")
        return try {
            Engine(EngineConfig(modelPath = path, backend = Backend.GPU(), cacheDir = context.cacheDir.path)).also { it.initialize() }
        } catch (t: Throwable) {
            status("GPU indisponível, usando o processador…")
            Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), cacheDir = context.cacheDir.path)).also { it.initialize() }
        }
    }

    fun cancel() { job?.cancel() }

    fun close() {
        job?.cancel()
        scope.launch { mutex.withLock { engine?.close(); engine = null } }
    }

    private suspend fun post(block: () -> Unit) = withContext(Dispatchers.Main) { block() }
}
