package com.italo.legendatradutor.core

/**
 * Pedidos para a IA do celular (Gemma 4 E2B). Curtos, porque o modelo é pequeno e escreve ~10-20 palavras/s.
 * E os "leitores" das respostas, que limpam o que o modelo devolve.
 */
object AiPrompts {

    const val SYSTEM = "Você é um professor de inglês paciente para um brasileiro iniciante. " +
        "Responda curto, simples e direto, sem enrolação e sem repetir a pergunta."

    fun explain(sentence: String, word: String?): String = buildString {
        append("Frase de um vídeo em inglês: \"").append(sentence).append("\"\n")
        if (!word.isNullOrBlank()) append("Palavra que eu não entendi: \"").append(word).append("\"\n")
        append("Em português, em até 5 linhas: 1) o sentido da frase no contexto; ")
        append("2) se houver gíria, phrasal verb ou expressão, o que significa e um exemplo curto")
        if (!word.isNullOrBlank()) append("; 3) o significado da palavra nesse contexto")
        append(".")
    }

    /** "Entender a frase" (volume + / toque longo): sentido + gramática + expressões, tudo junto e curto. */
    fun understand(sentence: String): String =
        "Frase de um vídeo em inglês: \"$sentence\"\n" +
            "Em português, em até 6 linhas: 1) o sentido no contexto; 2) a gramática principal (tempo verbal, por que " +
            "usou essas palavras), comparando com o português; 3) gírias, expressões ou phrasal verbs, se houver."

    fun simplify(sentence: String): String =
        "Rewrite this sentence in very simple English (A2 level), keeping the meaning. " +
            "Answer with ONLY the new sentence, nothing else.\nSentence: \"$sentence\""

    fun grammar(sentence: String): String =
        "Frase em inglês: \"$sentence\"\n" +
            "Explique em português, em até 4 linhas, a gramática principal dessa frase (tempo verbal, estrutura), " +
            "comparando com como se diria em português. Dê 1 exemplo novo curto."

    fun example(word: String, meaning: String): String =
        "Write ONE new short and simple English sentence using the word \"$word\" (meaning: $meaning). " +
            "Then, on the next line, its Portuguese translation. No explanations."

    fun summary(transcript: String): String =
        "These are subtitles from a video I watched:\n$transcript\n\n" +
            "1) Summarize it in 3 short sentences in very simple English.\n" +
            "2) Then write \"Words:\" and list 5 useful words from it, each with the Portuguese meaning, like: word = significado"

    fun questions(transcript: String): String =
        "These are subtitles from a video I watched:\n$transcript\n\n" +
            "Write exactly 3 short and simple questions in English about this video, to check if I understood it. " +
            "Number them 1., 2., 3. Only the questions."

    fun checkAnswer(transcript: String, question: String, answer: String): String =
        "Video subtitles:\n$transcript\n\nQuestion: $question\nMy answer: $answer\n\n" +
            "Em português, em até 3 linhas: diga se minha resposta faz sentido com o vídeo e corrija meu inglês " +
            "(mostre a frase corrigida em inglês). Seja gentil."

    fun diary(text: String): String =
        "Eu escrevi em inglês sobre o meu dia: \"$text\"\n" +
            "Mostre primeiro a versão corrigida em inglês natural, depois explique em português, em até 3 linhas, " +
            "os principais erros. Seja gentil e encorajador."

    /** Perguntas prontas para tirar dúvidas sobre a frase (e a palavra tocada, se houver). */
    fun quickQuestions(word: String?): List<String> =
        if (!word.isNullOrBlank()) listOf(
            "Por que “$word” foi usado aqui?",
            "Quando usar “$word”?",
            "Mais exemplos com “$word”",
            "Como se pronuncia “$word”?",
        ) else listOf(
            "Por que a frase foi montada assim?",
            "Qual o tempo verbal dessa frase?",
            "Tem alguma gíria ou expressão aqui?",
            "Como eu diria isso de outro jeito?",
        )

    /** Dúvida livre do aluno, sempre com o contexto da frase do vídeo. */
    fun ask(sentence: String, word: String?, question: String): String = buildString {
        append("Frase de um vídeo em inglês: \"").append(sentence).append("\"\n")
        if (!word.isNullOrBlank()) append("Palavra em foco: \"").append(word).append("\"\n")
        append("Pergunta do aluno: ").append(question.trim()).append("\n")
        append("Responda em português, em até 5 linhas, simples e direto, explicando o porquê ")
        append("e dando 1 ou 2 exemplos curtos em inglês com tradução. ")
        append("Se for sobre pronúncia, escreva como se fala usando sons do português.")
    }

    // ---------------- leitores das respostas

    /** Pega só a frase de uma resposta de uma linha (tira aspas, rótulos e explicações extras). */
    fun oneSentence(raw: String): String {
        val line = raw.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return line.replace(Regex("""^(simple english|new sentence|sentence|answer)\s*:\s*""", RegexOption.IGNORE_CASE), "")
            .trim().trim('"', '“', '”', '*').trim()
    }

    /** Lê "1. ... 2. ... 3. ..." (ou uma pergunta por linha). Devolve até 3 perguntas. */
    fun parseQuestions(raw: String): List<String> {
        val numbered = Regex("""(?m)^\s*\d+\s*[.)\-:]\s*(.+?)\s*$""").findAll(raw).map { it.groupValues[1].trim().trim('*').trim() }.toList()
        val list = numbered.ifEmpty { raw.lines().map { it.trim().trim('-', '*').trim() }.filter { it.endsWith("?") } }
        return list.filter { it.length > 3 }.take(3)
    }

    /** Lê a resposta do "novo exemplo": 1ª linha em inglês, 2ª linha em português. */
    fun parseExample(raw: String): Pair<String, String> {
        val lines = raw.lines().map { it.trim().trim('*').trim() }
            .map { it.replace(Regex("""^(english|portuguese|português|tradução|translation)\s*:\s*""", RegexOption.IGNORE_CASE), "") }
            .map { it.trim().trim('"', '“', '”').trim() }
            .filter { it.isNotEmpty() }
        return (lines.getOrNull(0) ?: "") to (lines.getOrNull(1) ?: "")
    }
}
