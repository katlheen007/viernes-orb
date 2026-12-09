package com.viernes.esfera

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/** Aparece en "Compartir" de la galería: manda los vídeos/fotos al Mac (a la carpeta entrada/). */
class CompartirActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Config.listo(this)) {
            Toast.makeText(this, "Primero configura ${Config.N}", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, AjustesActivity::class.java)); finish(); return
        }
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(@Suppress("DEPRECATION") (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)))
            Intent.ACTION_SEND_MULTIPLE -> @Suppress("DEPRECATION") (intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)).orEmpty()
            else -> emptyList()
        }
        if (uris.isEmpty()) { finish(); return }
        val clip = ClipData.newRawUri("viernes", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        val i = Intent(this, TrabajoService::class.java).setAction(TrabajoService.SUBIR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = clip
        try {
            startForegroundService(i)
            Toast.makeText(this, "Enviando a tu ordenador… te aviso cuando llegue", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, "No tengo permiso para leer ese archivo. Compártelo desde la Galería o Fotos.", Toast.LENGTH_LONG).show()
        }
        finish()
    }
}
