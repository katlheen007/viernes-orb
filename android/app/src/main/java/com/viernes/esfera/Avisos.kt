package com.viernes.esfera

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Notificaciones de Viernes: subidas al Mac y encargos (vídeos para CapCut) terminados. */
object Avisos {
    const val CANAL_LISTO = "listo"
    const val CANAL_TRABAJANDO = "trabajando"

    fun canales(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL_LISTO, "Encargos terminados", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CANAL_TRABAJANDO, "${Config.N} trabajando", NotificationManager.IMPORTANCE_LOW))
    }

    private fun abrirEsfera(c: Context) = PendingIntent.getActivity(
        c, 1, Intent(c, HablarActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun avisar(c: Context, titulo: String, texto: String, id: Int = (System.currentTimeMillis() % 100000).toInt()) {
        canales(c)
        val n = Notification.Builder(c, CANAL_LISTO)
            .setSmallIcon(R.drawable.ic_noti)
            .setContentTitle(titulo).setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto))
            .setContentIntent(abrirEsfera(c)).setAutoCancel(true).build()
        try { c.getSystemService(NotificationManager::class.java).notify(id, n) } catch (_: SecurityException) {}
    }

    fun trabajando(c: Context, texto: String, progreso: Int = -1): Notification {
        canales(c)
        return Notification.Builder(c, CANAL_TRABAJANDO)
            .setSmallIcon(R.drawable.ic_noti)
            .setContentTitle("${Config.N}").setContentText(texto)
            .setOngoing(true)
            .apply { if (progreso >= 0) setProgress(100, progreso, false) }
            .build()
    }

    data class Estado(val enCurso: Int, val listos: List<Triple<String, String, String>>)

    /** Pregunta al Mac por encargos terminados (cada uno se devuelve una sola vez). Fuera del hilo principal. */
    fun consultar(c: Context): Estado? = try {
        val con = URL(Config.url(c) + "/avisos").openConnection() as HttpURLConnection
        con.connectTimeout = 6000; con.readTimeout = 10000
        con.setRequestProperty("Authorization", "Bearer " + Config.token(c))
        if (con.responseCode != 200) null else {
            val j = JSONObject(con.inputStream.bufferedReader().readText())
            val arr = j.getJSONArray("listos")
            Estado(j.getInt("en_curso"), (0 until arr.length()).map {
                val o = arr.getJSONObject(it); Triple(o.optString("nombre"), o.optString("estado"), o.optString("detalle"))
            })
        }
    } catch (_: Exception) { null }

    /** Notifica lo terminado; devuelve cuántos siguen en curso (o -1 si no hay conexión). */
    fun revisar(c: Context): Int {
        val e = consultar(c) ?: return -1
        for ((nombre, estado, detalle) in e.listos) {
            if (estado == "listo") avisar(c, "🎬 Listo en CapCut", "Tu borrador «$nombre» ya está en CapCut. $detalle")
            else avisar(c, "Uy, el vídeo «$nombre» falló", detalle.ifBlank { "Pregúntale a ${Config.N} qué ha pasado." })
        }
        return e.enCurso
    }
}
