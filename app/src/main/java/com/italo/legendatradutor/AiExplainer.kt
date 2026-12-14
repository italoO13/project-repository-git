package com.italo.legendatradutor

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.italo.legendatradutor.core.AiPrompts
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

/** O que o app precisa de uma IA. A real roda no celular; nos testes entra uma falsa. */
interface LlmClient {
    fun isReady(): Boolean
    /** Todos os callbacks na thread principal. [onDone] recebe a resposta inteira ou um erro. */
    fun generate(
        prompt: String,
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
        onDone: (full: String, error: String?) -> Unit,
    )
    fun cancel()
    fun close()
}

/** Ponto único de acesso à IA (uma só cópia do modelo na memória). */
object Llm {
    /** Os testes trocam a IA por uma falsa aqui. */
    @Volatile var testOverride: LlmClient? = null
    @Volatile private var shared: AiExplainer? = null

    fun get(context: Context): LlmClient = testOverride ?: synchronized(this) {
        shared ?: AiExplainer(context.applicationContext).also { shared = it }
    }

    /** Libera a memória do modelo (chamado quando ninguém mais está usando). */
    fun release() = synchronized(this) { shared?.close(); shared = null }

    const val NOT_READY = "Baixe o modelo de IA na tela inicial do app primeiro."
}

/**
 * IA rodando no próprio celular (Gemma 4 E2B, ~2,6 GB, sem internet e sem API paga).
 * O modelo carrega no primeiro pedido (uns 10 a 20 segundos) e fica na memória.
 */
class AiExplainer(private val context: Context) : LlmClient {

    companion object {
        const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        const val MODEL_FILE = "gemma-4-E2B-it.litertlm"

        fun modelFile(context: Context): File = File(context.getExternalFilesDir("models"), MODEL_FILE)

        /** Considera pronto só se o arquivo tiver tamanho plausível (download completo). */
        fun isModelReady(context: Context): Boolean = modelFile(context).let { it.exists() && it.length() > 1_000_000_000L }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var job: Job? = null

    override fun isReady() = isModelReady(context)

    override fun generate(
        prompt: String,
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
        onDone: (full: String, error: String?) -> Unit,
    ) {
        job?.cancel()
        job = scope.launch {
            val full = StringBuilder()
            try {
                if (!isModelReady(context)) { post { onDone("", Llm.NOT_READY) }; return@launch }
                val e = mutex.withLock { engine ?: load { msg -> post { onStatus(msg) } }.also { engine = it } }
                post { onStatus("Pensando…") }
                var error: String? = null
                e.createConversation(ConversationConfig(systemInstruction = Contents.of(AiPrompts.SYSTEM))).use { conversation ->
                    conversation.sendMessageAsync(prompt)
                        .catch { err -> error = "Erro na IA: ${err.message}" }
                        .collect { piece ->
                            val text = piece.toString()
                            full.append(text)
                            post { onChunk(text) }
                        }
                }
                val finalError = error
                post { onDone(full.toString(), finalError) }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                post { onDone(full.toString(), "Erro na IA: ${t.message ?: t.javaClass.simpleName}") }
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

    override fun cancel() { job?.cancel() }

    override fun close() {
        job?.cancel()
        scope.launch { mutex.withLock { engine?.close(); engine = null } }
    }

    private suspend fun post(block: () -> Unit) = withContext(Dispatchers.Main) { block() }
}
