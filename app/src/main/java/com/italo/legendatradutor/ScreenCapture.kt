package com.italo.legendatradutor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.Display
import java.nio.ByteBuffer

/**
 * Espelha a tela numa "tela virtual" e guarda sempre o último quadro.
 * Quando o usuário toca no botão, convertemos esse quadro em imagem para o OCR.
 */
class ScreenCapture(
    private val context: Context,
    private val projection: MediaProjection,
    private val onStopped: () -> Unit,
) {
    private val thread = HandlerThread("captura-tela").apply { start() }
    private val handler = Handler(thread.looper)
    private val lock = Any()
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var latest: Image? = null
    private var width = 0
    private var height = 0

    /**
     * Tela virtual QUADRADA e fixa (lado [SIDE]): o Android encaixa nela a tela em pé ou deitada,
     * com faixas pretas. Assim nunca é preciso redimensionar ao girar (redimensionar deixava o
     * espelhamento com a orientação antiga e a imagem deformada). Na hora de ler, recorta só o conteúdo.
     */
    fun start() {
        // Android 14+: o callback precisa ser registrado antes de criar a tela virtual.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = onStopped()
        }, handler)
        val m = metrics()
        val side = minOf(SIDE, maxOf(m.widthPixels, m.heightPixels))
        val r = newReader(side, side)
        reader = r
        display = projection.createVirtualDisplay(
            "legenda-tradutor", side, side, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler,
        )
    }

    /** Nada a fazer ao girar: a tela virtual quadrada já comporta as duas orientações. */
    fun onDisplayChanged() {}

    /**
     * Último quadro, já recortado para a área com conteúdo (proporção da tela atual).
     * Tamanho: lado maior = [SIDE] (ou o tamanho real da tela, se menor).
     */
    fun snapshot(): Bitmap? = synchronized(lock) {
        val image = latest ?: return null
        try {
            val full = toBitmap(image)
            val m = metrics()
            val content = contentRect(full.width, full.height, m.widthPixels, m.heightPixels)
            if (content.width() == full.width && content.height() == full.height) full
            else Bitmap.createBitmap(full, content.left, content.top, content.width(), content.height()).also { full.recycle() }
        } catch (e: Exception) { null }
    }

    fun stop() {
        display?.release()
        display = null
        synchronized(lock) { latest?.close(); latest = null }
        reader?.close()
        reader = null
        try { projection.stop() } catch (_: Exception) {}
        thread.quitSafely()
    }

    companion object {
        const val SIDE = 1600

        fun contentRect(frameW: Int, frameH: Int, screenW: Int, screenH: Int): android.graphics.Rect =
            com.italo.legendatradutor.core.OverlayMath.letterboxContent(frameW, frameH, screenW, screenH)
                .let { android.graphics.Rect(it.left, it.top, it.right, it.bottom) }
    }

    private fun newReader(w: Int, h: Int): ImageReader {
        width = w
        height = h
        return ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3).apply {
            setOnImageAvailableListener({ r ->
                val image = try { r.acquireLatestImage() } catch (e: IllegalStateException) { null }
                if (image != null) synchronized(lock) {
                    latest?.close()
                    latest = image
                }
            }, handler)
        }
    }

    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val w = image.width
        val h = image.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowBytes = w * pixelStride
        val out = ByteArray(w * h * 4)
        if (pixelStride == 4) {
            for (row in 0 until h) {
                buffer.position(row * rowStride)
                buffer.get(out, row * w * 4, rowBytes)
            }
        } else {
            for (row in 0 until h) for (col in 0 until w) {
                val src = row * rowStride + col * pixelStride
                val dst = (row * w + col) * 4
                for (k in 0 until 4) out[dst + k] = buffer.get(src + k)
            }
        }
        buffer.rewind()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(out))
        return bitmap
    }

    @Suppress("DEPRECATION")
    private fun metrics(): DisplayMetrics {
        val dm = DisplayMetrics()
        val d = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        d.getRealMetrics(dm)
        return dm
    }
}
