package com.viernes.esfera

import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * "Oye Viernes": ajustes y encendido/apagado de la escucha.
 * Las frases se detectan DENTRO del móvil con Vosk, sin internet; el audio nunca sale del teléfono.
 * Con el botón de ajustes rápidos apagado, el micrófono no se usa para nada.
 */
object Escucha {
    private const val PREFS = "viernes"
    /** Modelo de español de Vosk dentro de assets/ (se copia al móvil la primera vez). */
    const val MODELO = "model-es"

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun activa(c: Context) = p(c).getBoolean("escucha", false)
    fun soloViernes(c: Context) = p(c).getBoolean("soloViernes", true)
    fun guardarSoloViernes(c: Context, v: Boolean) = p(c).edit().putBoolean("soloViernes", v).apply()

    /** ¿Lo oído es una llamada? «oye viernes» siempre; «viernes» a secas solo si está activado. */
    /** El nombre del asistente tal como lo reconoce el oído (minúsculas). */
    fun palabra(c: Context) = Config.nombre(c).lowercase().trim()

    fun esLlamada(c: Context, oido: String): Boolean {
        val t = oido.lowercase().trim()
        val n = Regex.escape(palabra(c))
        if (Regex("\\boye ($n|viernes)\\b").containsMatchIn(t)) return true
        return soloViernes(c) && Regex("\\b($n|viernes)\\b").containsMatchIn(t)
    }

    fun encender(c: Context) {
        p(c).edit().putBoolean("escucha", true).apply()
        val i = Intent(c, VozService::class.java).setAction(VozService.INICIAR)
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
    }
    fun apagar(c: Context) {
        p(c).edit().putBoolean("escucha", false).apply()
        c.stopService(Intent(c, VozService::class.java))
    }
    /** La esfera abierta necesita el micrófono: el detector se aparta mientras tanto. */
    fun pausar(c: Context) { if (activa(c)) mandar(c, VozService.PAUSAR) }
    fun reanudar(c: Context) { if (activa(c)) mandar(c, VozService.REANUDAR) }
    private fun mandar(c: Context, accion: String) {
        try { c.startService(Intent(c, VozService::class.java).setAction(accion)) } catch (e: Exception) { }
    }
}
