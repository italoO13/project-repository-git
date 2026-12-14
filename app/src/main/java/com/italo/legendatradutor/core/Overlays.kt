package com.italo.legendatradutor.core

data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int) = x in left..right && y in top..bottom
}

object OverlayMath {

    /** Tira do OCR o texto das nossas próprias janelas (botão, legenda dupla), para o app não ler a si mesmo. */
    fun excludeOwnWindows(lines: List<OcrLine>, ownWindows: List<IntRect>): List<OcrLine> =
        lines.filterNot { line -> ownWindows.any { it.contains(line.centerX, line.centerY) } }

    /**
     * Onde colocar a tradução da legenda dupla: logo acima da legenda em inglês.
     * Se não couber em cima, vai logo abaixo.
     */
    fun dualY(subtitleTop: Int, subtitleBottom: Int, dualHeight: Int, margin: Int, screenHeight: Int): Int {
        val above = subtitleTop - dualHeight - margin
        if (above >= 0) return above
        return (subtitleBottom + margin).coerceAtMost((screenHeight - dualHeight).coerceAtLeast(0))
    }

    /**
     * Posição final da legenda dupla: a automática (acima da legenda) + o deslocamento que você arrastou,
     * sem sair da tela.
     */
    fun dualWithOffset(autoY: Int, offsetY: Int, dualHeight: Int, screenHeight: Int): Int =
        (autoY + offsetY).coerceIn(0, (screenHeight - dualHeight).coerceAtLeast(0))

    /**
     * A captura usa uma tela virtual quadrada: a tela real (em pé ou deitada) aparece centralizada,
     * com faixas pretas. Devolve onde está o conteúdo dentro do quadro.
     */
    fun letterboxContent(frameW: Int, frameH: Int, screenW: Int, screenH: Int): IntRect {
        if (screenW <= 0 || screenH <= 0) return IntRect(0, 0, frameW, frameH)
        val scale = minOf(frameW.toFloat() / screenW, frameH.toFloat() / screenH)
        val cw = (screenW * scale).toInt().coerceIn(1, frameW)
        val ch = (screenH * scale).toInt().coerceIn(1, frameH)
        val x = (frameW - cw) / 2
        val y = (frameH - ch) / 2
        return IntRect(x, y, x + cw, y + ch)
    }

    /** Depois de arrastar, o botão gruda na borda mais próxima. Devolve o x final. */
    fun snapX(x: Int, viewWidth: Int, screenWidth: Int, margin: Int): Int =
        if (x + viewWidth / 2 < screenWidth / 2) margin else screenWidth - viewWidth - margin
}

object AppMatcher {

    val DEFAULT_APPS = listOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.instagram.android",
        "com.zhiliaoapp.musically",       // TikTok
        "com.ss.android.ugc.trill",       // TikTok (outra região)
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.brave.browser",
        "com.reddit.frontpage",
        "com.twitter.android",
        "com.facebook.katana",
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.italo.legendatradutor",      // o próprio modo demo
    ) + listOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "deezer.android.app",
        "com.amazon.mp3",
    )

    /** Apps de música: a letra ocupa a tela toda, então o painel abre em "texto da tela" para você tocar no verso. */
    val MUSIC_APPS = setOf("com.spotify.music", "com.google.android.apps.youtube.music", "deezer.android.app", "com.amazon.mp3")

    fun isMusic(pkg: String?) = pkg != null && pkg in MUSIC_APPS

    /** Pacotes do sistema que aparecem por cima (cortina, teclado): não mudam a decisão. */
    private val transient = setOf("com.android.systemui", "com.google.android.inputmethod.latin", "com.miui.securitycenter")

    /**
     * Decide se o botão aparece. Devolve null quando o app em primeiro plano é "passageiro"
     * (ex.: puxou a cortina) e a decisão anterior deve ser mantida.
     */
    fun shouldShow(foregroundPackage: String?, autoMode: Boolean, apps: Collection<String>): Boolean? {
        if (!autoMode) return true
        if (foregroundPackage == null || foregroundPackage in transient) return null
        return foregroundPackage in apps
    }
}
