package com.italo.legendatradutor

import android.os.Handler
import android.os.Looper

/**
 * IA falsa para os testes: responde rápido e sempre igual, no formato que um modelo pequeno costuma
 * responder (com rótulos, aspas e linhas extras), para testar também a limpeza das respostas.
 */
class FakeLlm : LlmClient {
    private val main = Handler(Looper.getMainLooper())
    val prompts = mutableListOf<String>()
    var cancelled = 0

    override fun isReady() = true

    override fun generate(prompt: String, onStatus: (String) -> Unit, onChunk: (String) -> Unit, onDone: (String, String?) -> Unit) {
        prompts += prompt
        val answer = when {
            prompt.contains("Pergunta do aluno") -> "Usa-se “have” com o particípio para falar de algo que começou antes e continua. Ex.: I have lived here (Eu moro aqui)."
            prompt.contains("Rewrite this sentence") -> "Simple English: \"I wanted to tell you something.\"\n\nThis keeps the meaning."
            prompt.contains("gramática principal") -> "Present perfect continuous: ação que começou no passado e continua. Em português: \"venho querendo\"."
            prompt.contains("Write ONE new") -> "English: \"She kept trying every day.\"\nTradução: Ela continuou tentando todo dia."
            prompt.contains("Summarize") -> "He kept going. She was calm.\nWords: kept = continuou; calm = calmo"
            prompt.contains("exactly 3") -> "Sure!\n1. What did he keep doing?\n2. Why was she calm?\n3. What should they do next week?"
            prompt.contains("My answer") -> "Boa! Corrigido: \"He kept going.\""
            prompt.contains("escrevi em inglês") -> "Corrected: \"Today I watched a video.\"\nVocê usou bem o passado."
            else -> "Significa continuar mesmo com dificuldade."
        }
        main.post { onStatus("Pensando…") }
        val pieces = answer.chunked(12)
        pieces.forEachIndexed { i, p -> main.postDelayed({ onChunk(p) }, 30L * (i + 1)) }
        main.postDelayed({ onDone(answer, null) }, 30L * (pieces.size + 2))
    }

    override fun cancel() { cancelled++ }
    override fun close() {}
}
