package com.italo.legendatradutor.core

/** Uma expressão (idiom ou phrasal verb) e o sentido em português. */
data class Idiom(val phrase: String, val meaning: String) {
    val tokens: List<String> = phrase.split(" ")
}

/**
 * Expressões comuns que o tradutor traduz ao pé da letra (e erra).
 * "someone"/"something" casam com qualquer palavra; "one's" casa com my/your/his/her/its/our/their.
 */
object Idioms {

    val LIST: List<Idiom> = listOf(
        // ----- expressões
        "call it a day" to "encerrar por hoje",
        "hang in there" to "aguenta firme",
        "break a leg" to "boa sorte (antes de uma apresentação)",
        "piece of cake" to "moleza, muito fácil",
        "under the weather" to "meio doente, indisposto",
        "on the same page" to "de acordo, alinhados",
        "out of the blue" to "do nada, de repente",
        "the last straw" to "a gota d'água",
        "a big deal" to "algo importante",
        "no big deal" to "não é nada demais",
        "not a big deal" to "não é nada demais",
        "by the way" to "aliás, a propósito",
        "at the end of the day" to "no fim das contas",
        "in the long run" to "a longo prazo",
        "once in a while" to "de vez em quando",
        "every now and then" to "de vez em quando",
        "sooner or later" to "mais cedo ou mais tarde",
        "it's up to you" to "você decide",
        "up to you" to "você decide",
        "make sense" to "fazer sentido",
        "makes sense" to "faz sentido",
        "make up one's mind" to "decidir-se",
        "change one's mind" to "mudar de ideia",
        "keep in mind" to "ter em mente",
        "on purpose" to "de propósito",
        "by accident" to "sem querer",
        "in a nutshell" to "resumindo",
        "get the hang of" to "pegar o jeito de",
        "cut it out" to "pare com isso",
        "take it easy" to "vá com calma, relaxe",
        "take your time" to "não tenha pressa",
        "my bad" to "foi mal",
        "i'm down" to "tô dentro",
        "i'm in" to "tô dentro",
        "count me in" to "pode contar comigo",
        "count me out" to "tô fora",
        "no way" to "de jeito nenhum / não acredito",
        "for real" to "sério mesmo",
        "what's up" to "e aí, o que houve",
        "what's going on" to "o que está acontecendo",
        "you know what" to "quer saber",
        "i mean" to "quer dizer",
        "kind of" to "meio que",
        "sort of" to "meio que",
        "a lot of" to "muito(s)",
        "as well" to "também",
        "at least" to "pelo menos",
        "at all" to "de jeito nenhum / nada",
        "after all" to "afinal",
        "in fact" to "na verdade",
        "of course" to "claro",
        "right away" to "imediatamente",
        "all of a sudden" to "de repente",
        "so far" to "até agora",
        "for good" to "para sempre, de vez",
        "on the other hand" to "por outro lado",
        "it's not worth it" to "não vale a pena",
        "worth it" to "vale a pena",
        "used to" to "costumava",
        "be supposed to" to "deveria (era para)",
        "supposed to" to "deveria (era para)",
        "had better" to "é melhor (que)",
        "would rather" to "preferiria",
        "can't stand" to "não suportar",
        "can't help" to "não conseguir evitar",
        "feel like" to "estar a fim de / sentir que",
        "look forward to" to "estar ansioso por",
        "be about to" to "estar prestes a",
        "about to" to "prestes a",
        "pull someone's leg" to "zoar alguém, brincar",
        "spill the beans" to "contar o segredo",
        "cost an arm and a leg" to "custar os olhos da cara",
        "hit the road" to "pegar a estrada, ir embora",
        "hit the sack" to "ir dormir",
        "get over it" to "supera isso",
        "you got this" to "você consegue",
        "i've got this" to "deixa comigo",
        "go for it" to "vai fundo",
        "never mind" to "deixa pra lá",
        "fair enough" to "justo, tudo bem",
        "same here" to "eu também",
        "it's on me" to "é por minha conta",
        "keep an eye on" to "ficar de olho em",
        "out of nowhere" to "do nada",
        "behind someone's back" to "pelas costas de alguém",
        "get on someone's nerves" to "dar nos nervos de alguém",
        "be into" to "gostar de, curtir",
        "been meaning to" to "estar querendo (há um tempo)",
        "way better" to "muito melhor",
        "way more" to "muito mais",
        // ----- phrasal verbs
        "figure out" to "descobrir, entender",
        "find out" to "descobrir (uma informação)",
        "give up" to "desistir",
        "come up with" to "ter (uma ideia), inventar",
        "catch up" to "colocar o papo em dia / alcançar",
        "catch up with" to "alcançar / colocar o papo em dia com",
        "cover for someone" to "substituir / acobertar alguém",
        "look up" to "procurar (informação)",
        "look after" to "cuidar de",
        "look for" to "procurar",
        "run out of" to "ficar sem",
        "get along" to "se dar bem",
        "get along with" to "se dar bem com",
        "get over" to "superar",
        "get up" to "levantar(-se)",
        "get rid of" to "livrar-se de",
        "get back" to "voltar",
        "go on" to "continuar / acontecer",
        "go out" to "sair",
        "go through" to "passar por (dificuldade)",
        "hang out" to "sair, passar tempo junto",
        "hold on" to "espera aí",
        "keep going" to "continuar",
        "keep up" to "acompanhar o ritmo",
        "let down" to "decepcionar",
        "make up" to "inventar / fazer as pazes",
        "pick up" to "buscar / pegar / aprender",
        "point out" to "apontar, destacar",
        "put off" to "adiar",
        "put up with" to "aguentar, tolerar",
        "set up" to "montar, organizar",
        "show up" to "aparecer",
        "turn out" to "acabar sendo",
        "turn down" to "recusar / abaixar",
        "work out" to "dar certo / malhar",
        "break up" to "terminar (namoro)",
        "bring up" to "mencionar / criar (filhos)",
        "calm down" to "acalmar-se",
        "check out" to "dar uma olhada",
        "end up" to "acabar (fazendo/ficando)",
        "fall apart" to "desmoronar",
        "freak out" to "surtar",
        "give in" to "ceder",
        "grow up" to "crescer",
        "mess up" to "estragar, fazer besteira",
        "move on" to "seguir em frente",
        "pass out" to "desmaiar",
        "run into" to "encontrar por acaso",
        "settle down" to "sossegar, assentar",
        "shut up" to "cala a boca",
        "sort out" to "resolver",
        "take off" to "decolar / tirar (roupa) / fazer sucesso",
        "take over" to "assumir o controle",
        "think over" to "pensar bem",
        "wake up" to "acordar",
        "watch out" to "cuidado",
        "zone out" to "viajar, se distrair",
    ).map { (p, m) -> Idiom(p, m) }

    internal val irregular = mapOf(
        "got" to "get", "gotten" to "get", "went" to "go", "gone" to "go", "came" to "come", "took" to "take",
        "taken" to "take", "made" to "make", "gave" to "give", "given" to "give", "ran" to "run", "kept" to "keep",
        "fell" to "fall", "fallen" to "fall", "broke" to "break", "broken" to "break", "brought" to "bring",
        "caught" to "catch", "found" to "find", "held" to "hold", "grew" to "grow", "grown" to "grow",
        "woke" to "wake", "woken" to "wake", "thought" to "think", "saw" to "see", "seen" to "see",
        "was" to "be", "were" to "be", "is" to "be", "are" to "be", "am" to "be", "been" to "be", "'m" to "be",
        "costs" to "cost", "had" to "have", "has" to "have",
    )

    private val possessives = setOf("my", "your", "his", "her", "its", "our", "their")

    private fun forms(token: String): Set<String> {
        val f = WordInsights.baseForms(token).toMutableSet()
        irregular[token]?.let { f += it }
        if (token.endsWith("ing") && token.length > 5 && token[token.length - 4] == token[token.length - 5]) {
            f += token.dropLast(4) // "running" -> "run"
        }
        if (token.endsWith("ed") && token.length > 4 && token[token.length - 3] == token[token.length - 4]) {
            f += token.dropLast(3) // "stopped" -> "stop"
        }
        return f
    }

    private fun matches(pattern: String, token: String, first: Boolean): Boolean = when (pattern) {
        "someone", "something" -> true
        "someone's" -> token.endsWith("'s") || token in possessives
        "one's" -> token in possessives
        else -> if (first) pattern in forms(token) || pattern == token else pattern == token || (pattern.length > 3 && pattern in forms(token))
    }

    /** Expressões na frase, as mais longas primeiro, sem sobrepor uma dentro da outra. */
    fun find(sentence: String): List<Idiom> {
        val tokens = Tokenizer.words(sentence).map { Tokenizer.normalize(it.word) }
        val hits = mutableListOf<Pair<IntRange, Idiom>>()
        for (idiom in LIST.sortedByDescending { it.tokens.size }) {
            val n = idiom.tokens.size
            for (start in 0..tokens.size - n) {
                val ok = (0 until n).all { k -> matches(idiom.tokens[k], tokens[start + k], first = k == 0) }
                if (ok) {
                    val range = start until start + n
                    if (hits.none { (r, _) -> r.first <= range.last && range.first <= r.last }) hits += range to idiom
                    break
                }
            }
        }
        return hits.sortedBy { it.first.first }.map { it.second }
    }

    fun describe(i: Idiom) = "💬 ${i.phrase} = ${i.meaning}"
}
