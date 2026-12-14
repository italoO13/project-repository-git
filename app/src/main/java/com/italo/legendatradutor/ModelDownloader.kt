package com.italo.legendatradutor

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/** Baixa o modelo de IA (2,6 GB) pelo gerenciador de downloads do Android. */
object ModelDownloader {

    sealed class Status {
        object None : Status()
        data class Running(val percent: Int) : Status()
        object Done : Status()
        data class Failed(val reason: String) : Status()
    }

    private fun partFile(context: Context) = File(context.getExternalFilesDir("models"), AiExplainer.MODEL_FILE + ".part")
    private fun sp(context: Context) = context.getSharedPreferences("model", Context.MODE_PRIVATE)

    fun start(context: Context, allowMobileData: Boolean) {
        partFile(context).delete()
        val req = DownloadManager.Request(Uri.parse(AiExplainer.MODEL_URL))
            .setTitle("Modelo de IA (Gemma 4 E2B)")
            .setDescription("Legenda Tradutor — explicações offline")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(allowMobileData)
            .setDestinationInExternalFilesDir(context, "models", AiExplainer.MODEL_FILE + ".part")
        val id = context.getSystemService(DownloadManager::class.java).enqueue(req)
        sp(context).edit().putLong("id", id).apply()
    }

    fun cancel(context: Context) {
        val id = sp(context).getLong("id", -1)
        if (id >= 0) context.getSystemService(DownloadManager::class.java).remove(id)
        sp(context).edit().remove("id").apply()
        partFile(context).delete()
    }

    fun delete(context: Context) {
        cancel(context)
        AiExplainer.modelFile(context).delete()
    }

    /** Atualiza e devolve a situação. Quando termina, renomeia o arquivo para o nome final. */
    fun status(context: Context): Status {
        if (AiExplainer.isModelReady(context)) return Status.Done
        val id = sp(context).getLong("id", -1)
        if (id < 0) return Status.None
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) return Status.None
            val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val part = partFile(context)
                    if (part.exists()) part.renameTo(AiExplainer.modelFile(context))
                    sp(context).edit().remove("id").apply()
                    if (AiExplainer.isModelReady(context)) Status.Done else Status.Failed("arquivo incompleto")
                }
                DownloadManager.STATUS_FAILED -> {
                    sp(context).edit().remove("id").apply()
                    Status.Failed("código ${c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))}")
                }
                else -> Status.Running(if (total > 0) (done * 100 / total).toInt() else 0)
            }
        }
    }
}
