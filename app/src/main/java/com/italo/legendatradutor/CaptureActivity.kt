package com.italo.legendatradutor

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * Tela invisível que pede ao Android a permissão de capturar a tela e liga o botão.
 * Usada pela tela inicial e pelo atalho das configurações rápidas.
 */
class CaptureActivity : Activity() {

    private val request = 42

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (OverlayService.instance != null) { finish(); return }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permita “sobrepor a outros apps” para o botão aparecer", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            finish()
            return
        }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            // Força "tela inteira" (no Android 14 o padrão pode ser "um app só").
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, request)
    }

    @Deprecated("API antiga, mas simples e suficiente aqui")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == request && resultCode == RESULT_OK && data != null) {
            OverlayService.start(this, resultCode, data)
            if (intent.getBooleanExtra(EXTRA_OPEN_DEMO, false)) {
                startActivity(Intent(this, DemoActivity::class.java))
            }
        } else if (requestCode == request) {
            Toast.makeText(this, "Sem a permissão de captura o app não consegue ler a legenda", Toast.LENGTH_LONG).show()
        }
        finish()
    }

    companion object {
        const val EXTRA_OPEN_DEMO = "open_demo"
    }
}
