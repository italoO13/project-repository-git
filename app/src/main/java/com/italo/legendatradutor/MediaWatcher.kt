package com.italo.legendatradutor

import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler

/**
 * Observa os players (YouTube etc.) para o "pausou, traduziu":
 * avisa quando o estado muda (tocando/pausado). Precisa do acesso às notificações.
 */
class MediaWatcher(
    private val context: Context,
    private val handler: Handler,
    private val onStateChanged: (state: Int, player: String) -> Unit,
) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val watched = mutableListOf<MediaController>()

    private val callbacks = HashMap<MediaController, MediaController.Callback>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        rewatch(controllers ?: emptyList())
    }

    fun start(): Boolean {
        if (!MediaControl.hasSessionAccess(context)) return false
        return try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, MediaControl.listenerComponent(context), handler)
            rewatch(manager.getActiveSessions(MediaControl.listenerComponent(context)))
            true
        } catch (e: SecurityException) {
            false
        }
    }

    private fun rewatch(controllers: List<MediaController>) {
        watched.forEach { c -> callbacks.remove(c)?.let { c.unregisterCallback(it) } }
        watched.clear()
        controllers.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    state?.let { onStateChanged(it.state, c.packageName) }
                }
            }
            c.registerCallback(cb, handler)
            callbacks[c] = cb
            watched += c
        }
    }

    fun stop() {
        try { manager.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
        watched.forEach { c -> callbacks.remove(c)?.let { c.unregisterCallback(it) } }
        watched.clear()
    }
}
