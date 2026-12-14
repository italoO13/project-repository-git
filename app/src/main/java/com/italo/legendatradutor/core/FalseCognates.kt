package com.italo.legendatradutor.core

/** Um "falso amigo": parece uma palavra do português, mas significa outra coisa. */
data class FalseFriend(val word: String, val means: String, val notThis: String)

/** Lista fixa (não precisa de IA): aparece um aviso no painel quando a frase tem uma dessas palavras. */
object FalseCognates {

    val LIST = listOf(
        FalseFriend("actually", "na verdade", "atualmente"),
        FalseFriend("pretend", "fingir", "pretender"),
        FalseFriend("push", "empurrar", "puxar"),
        FalseFriend("parents", "pais (pai e mãe)", "parentes"),
        FalseFriend("realize", "perceber, dar-se conta", "realizar"),
        FalseFriend("eventually", "no fim das contas, mais cedo ou mais tarde", "eventualmente"),
        FalseFriend("exquisite", "requintado, delicado", "esquisito"),
        FalseFriend("intend", "pretender, ter a intenção", "entender"),
        FalseFriend("library", "biblioteca", "livraria"),
        FalseFriend("lunch", "almoço", "lanche"),
        FalseFriend("college", "faculdade", "colégio"),
        FalseFriend("costume", "fantasia, traje", "costume"),
        FalseFriend("fabric", "tecido", "fábrica"),
        FalseFriend("sensible", "sensato", "sensível"),
        FalseFriend("support", "apoiar", "suportar (aguentar)"),
        FalseFriend("attend", "frequentar, comparecer", "atender"),
        FalseFriend("assume", "supor", "assumir"),
        FalseFriend("injury", "ferimento, lesão", "injúria"),
        FalseFriend("legend", "lenda", "legenda"),
        FalseFriend("novel", "romance (livro)", "novela"),
        FalseFriend("prejudice", "preconceito", "prejuízo"),
        FalseFriend("resume", "retomar, continuar", "resumir"),
        FalseFriend("retired", "aposentado", "retirado"),
        FalseFriend("tenant", "inquilino", "tenente"),
        FalseFriend("argument", "discussão, briga", "argumento"),
        FalseFriend("anthem", "hino", "antena"),
        FalseFriend("comprehensive", "abrangente, completo", "compreensivo"),
        FalseFriend("data", "dados", "data (dia)"),
        FalseFriend("enroll", "matricular-se", "enrolar"),
        FalseFriend("exit", "saída", "êxito"),
        FalseFriend("hazard", "perigo, risco", "azar"),
        FalseFriend("lecture", "palestra, aula", "leitura"),
        FalseFriend("mayor", "prefeito", "maior"),
        FalseFriend("notice", "perceber, aviso", "notícia"),
        FalseFriend("ordinary", "comum", "ordinário (de má qualidade)"),
        FalseFriend("policy", "política (regra)", "polícia"),
        FalseFriend("record", "gravar, registro", "recordar"),
        FalseFriend("terrific", "ótimo, incrível", "terrível"),
        FalseFriend("appoint", "nomear, marcar", "apontar"),
        FalseFriend("balcony", "sacada, varanda", "balcão"),
        FalseFriend("cigar", "charuto", "cigarro"),
        FalseFriend("collar", "gola, coleira", "colar"),
        FalseFriend("deception", "engano, fraude", "decepção"),
        FalseFriend("pull", "puxar", "pular"),
    )

    private val byWord = LIST.associateBy { it.word }

    /** Falsos amigos presentes na frase (aceita plural/passado/gerúndio simples). */
    fun find(sentence: String): List<FalseFriend> {
        val found = LinkedHashMap<String, FalseFriend>()
        for (token in Tokenizer.words(sentence)) {
            val hit = WordInsights.baseForms(token.word).firstNotNullOfOrNull { byWord[it] }
            if (hit != null) found[hit.word] = hit
        }
        return found.values.toList()
    }

    fun describe(f: FalseFriend) = "⚠ ${f.word} = ${f.means} (não é “${f.notThis}”)"
}
