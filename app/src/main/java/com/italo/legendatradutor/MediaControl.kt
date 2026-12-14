package com.italo.legendatradutor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent

/**
 * Controla o vídeo de outro app.
 * - Com "acesso às notificações" liberado: fala direto com o player (pausar, continuar, voltar 5s).
 * - Sem a permissão: usa o mesmo comando do botão play/pause do fone (só pausar/continuar).
 * Só manda "continuar" se fomos nós que pausamos algo que estava tocando.
 */
object MediaControl {

    const val ACTION_DEMO = "com.italo.legendatradutor.DEMO_MEDIA"
    const val EXTRA_COMMAND = "cmd"
    const val CMD_PAUSE = "pause"
    const val CMD_PLAY = "play"
    const val CMD_REWIND = "rewind"

    fun listenerComponent(context: Context) = ComponentName(context, MediaListenerService::class.java)

    fun hasSessionAccess(context: Context): Boolean {
        if (!BuildConfig.COMPLETO) return false
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(":").any { ComponentName.unflattenFromString(it) == listenerComponent(context) }
    }

    fun sessions(context: Context): List<MediaController> {
        if (!hasSessionAccess(context)) return emptyList()
        return try {
            context.getSystemService(MediaSessionManager::class.java).getActiveSessions(listenerComponent(context))
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    private fun controller(context: Context): MediaController? {
        val all = sessions(context)
        return all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
    }

    fun isPlaying(context: Context): Boolean =
        sessions(context).any { it.playbackState?.state == PlaybackState.STATE_PLAYING } ||
            context.getSystemService(AudioManager::class.java).isMusicActive

    /** Devolve true se havia vídeo/áudio tocando (e por isso mandamos pausar). */
    fun pause(context: Context): Boolean {
        val c = controller(context)
        if (c != null) {
            if (c.playbackState?.state != PlaybackState.STATE_PLAYING) return false
            c.transportControls.pause()
            return true
        }
        notifyDemo(context, CMD_PAUSE)
        val audio = context.getSystemService(AudioManager::class.java)
        val wasPlaying = audio.isMusicActive
        if (wasPlaying) sendKey(audio, KeyEvent.KEYCODE_MEDIA_PAUSE)
        return wasPlaying
    }

    fun resume(context: Context, wasPlaying: Boolean) {
        val c = controller(context)
        if (c != null) {
            if (wasPlaying) c.transportControls.play()
            return
        }
        notifyDemo(context, CMD_PLAY)
        if (wasPlaying) sendKey(context.getSystemService(AudioManager::class.java), KeyEvent.KEYCODE_MEDIA_PLAY)
    }

    /** Volta [ms] e continua tocando. Devolve false se não houver como (sem permissão ou player sem suporte). */
    fun rewindAndPlay(context: Context, ms: Long = 5000): Boolean {
        val c = controller(context)
        if (c == null) {
            // Sem acesso ao player: só o modo demo entende este aviso.
            notifyDemo(context, CMD_REWIND)
            return false
        }
        val state = c.playbackState ?: return false
        if (state.actions and PlaybackState.ACTION_SEEK_TO == 0L) return false
        c.transportControls.seekTo((currentPosition(state) - ms).coerceAtLeast(0))
        c.transportControls.play()
        return true
    }

    fun currentPosition(state: PlaybackState): Long {
        var position = state.position
        if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) {
            position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        }
        return position
    }

    private fun sendKey(audio: AudioManager, code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** O modo demo escuta este aviso interno quando o app não tem acesso ao player. */
    private fun notifyDemo(context: Context, command: String) {
        context.sendBroadcast(Intent(ACTION_DEMO).setPackage(context.packageName).putExtra(EXTRA_COMMAND, command))
    }
}
