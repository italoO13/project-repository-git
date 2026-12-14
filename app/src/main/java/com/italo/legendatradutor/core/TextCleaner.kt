package com.italo.legendatradutor.core

object TextCleaner {

    private val bracketed = Regex("""[\[(][^\])]{0,30}[\])]""")   // [Music], (laughs)
    private val musicNotes = Regex("""[♪♫]""")
    private val leadingDash = Regex("""^\s*[-–—]\s*""")
    private val spaces = Regex("""\s+""")
    private val spaceBeforePunct = Regex("""\s+([,.!?;:])""")

    /** Junta as linhas da legenda numa frase só e tira o "lixo" comum de legendas. */
    fun clean(lines: List<String>): String {
        val joined = lines.joinToString(" ") { line ->
            leadingDash.replace(musicNotes.replace(line, " ").trim(), "")
        }
        var text = bracketed.replace(joined, " ")
        text = text.replace('|', 'I') // erro clássico de OCR: "I" lido como "|"
        text = spaces.replace(text, " ")
        text = spaceBeforePunct.replace(text, "$1")
        return text.trim()
    }
}
