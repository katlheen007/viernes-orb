package com.viernes.esfera

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Botón de ajustes rápidos «Oye Viernes»: encendido = espera a que la llames; apagado = el micro no se usa. */
class TileOyeViernes : TileService() {
    override fun onStartListening() = pintar()
    override fun onClick() {
        if (Escucha.activa(this)) { Escucha.apagar(this); pintar(); return }
        // Encender necesita una pantalla visible un instante (Android no deja usar el micro desde segundo plano)
        abrir(Intent(this, ActivarVozActivity::class.java))
    }
    private fun pintar() {
        qsTile?.apply {
            state = if (Escucha.activa(this@TileOyeViernes)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (Escucha.activa(this@TileOyeViernes)) "Escuchando" else "Apagado"
            updateTile()
        }
    }
    private fun abrir(i: Intent) = abrirDesdeTile(this, i)
}

/** Botón de ajustes rápidos «Hablar con Viernes»: abre la esfera, igual que el widget. */
class TileHablar : TileService() {
    override fun onClick() = abrirDesdeTile(this, Intent(this, HablarActivity::class.java))
}

@Suppress("DEPRECATION")
private fun abrirDesdeTile(t: TileService, i: Intent) {
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34)
        t.startActivityAndCollapse(PendingIntent.getActivity(t, i.component.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    else t.startActivityAndCollapse(i)
}

/** Pantalla invisible de un instante: pide el micro si falta y enciende la escucha. */
class ActivarVozActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1)
        else { Escucha.encender(this); listo() }
    }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) Escucha.encender(this)
        listo()
    }
    private fun listo() {
        TileService.requestListeningState(this, android.content.ComponentName(this, TileOyeViernes::class.java))
        finish()
    }
}
