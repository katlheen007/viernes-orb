package com.viernes.esfera

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Viernes en la nube (sin el Mac y sin pagar API): el móvil deja la pregunta en buzon/entrada/ del repo VIERNES;
 * eso despierta una tarea de Claude Code en la nube (con tu suscripción) que la contesta como Viernes y deja
 * la respuesta en buzon/respuestas/<id>.json, en main o en la rama claude/buzon-<id>. Tarda un par de minutos.
 */
object Buzon {
    private const val PREFS = "buzon"
    /** Cuánto esperamos una respuesta antes de rendirnos. */
    const val ESPERA_MAX = 25 * 60_000L

    /** Manda la pregunta. Devuelve true si llegó a GitHub. Fuera del hilo principal. */
    fun enviar(c: Context, texto: String, mensajeId: String): Boolean {
        val id = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + "-" + (1000..9999).random()
        val historial = JSONArray()
        Charla.historial(c).filter { it.id != mensajeId }.forEach {
            historial.put(JSONObject().put("de", if (it.deMi) "ella" else "viernes").put("texto", it.texto))
        }
        val j = JSONObject()
            .put("id", id)
            .put("texto", texto)
            .put("fecha", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
            .put("desde", "móvil (el Mac no contestaba)")
            .put("historial", historial)
        if (!Github.crear(c, "buzon/entrada/$id.json", j.toString(1).toByteArray(), "Viernes (móvil): pregunta para la nube")) return false
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(id, JSONObject().put("mensaje", mensajeId).put("desde", System.currentTimeMillis()).toString()).apply()
        BuzonService.vigilar(c)
        return true
    }

    fun pendientes(c: Context): Map<String, JSONObject> =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            try { k to JSONObject(v as String) } catch (_: Exception) { null }
        }.toMap()

    private fun quitar(c: Context, id: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(id).apply()

    /** Mira si ya está la respuesta de `id`. Devuelve true si la ha procesado (o se ha rendido). */
    fun revisar(c: Context, id: String, info: JSONObject): Boolean {
        val mensajeId = info.optString("mensaje")
        for (ref in listOf("claude/buzon-$id", "main")) {
            val bytes = Github.leer(c, "buzon/respuestas/$id.json", ref) ?: continue
            val j = try { JSONObject(String(bytes)) } catch (_: Exception) { continue }
            val (texto, docsEnTexto) = Etiquetas.docs(j.optString("respuesta"), ref)
            val docs = docsEnTexto.toMutableList()
            j.optJSONArray("documentos")?.let { a -> for (i in 0 until a.length()) docs += Etiquetas.Doc(a.getString(i).removePrefix("./"), ref) }
            Charla.respondida(c, mensajeId)
            val m = Charla.Mensaje(Charla.nuevoId(), false, texto.ifBlank { "Listo." }, docs.distinctBy { it.ruta })
            Charla.agregar(c, m)
            if (!ChatActivity.abierta) notificar(c, m)
            quitar(c, id)
            return true
        }
        if (System.currentTimeMillis() - info.optLong("desde") > ESPERA_MAX) {
            Charla.respondida(c, mensajeId)
            Charla.agregar(c, Charla.Mensaje(Charla.nuevoId(), false,
                "La ${Config.N} de la nube no ha contestado. Puede que se haya llegado al límite de hoy, o que la tarea esté pausada. Vuelve a probar más tarde."))
            quitar(c, id)
            return true
        }
        return false
    }

    private fun notificar(c: Context, m: Charla.Mensaje) {
        Avisos.canales(c)
        val abrir = PendingIntent.getActivity(c, 5, Intent(c, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val titulo = if (m.docs.isNotEmpty()) "📄 ${Config.N} te dejó un documento" else "💬 ${Config.N} te contesta"
        val n = Notification.Builder(c, Avisos.CANAL_LISTO)
            .setSmallIcon(R.drawable.ic_noti)
            .setContentTitle(titulo).setContentText(m.texto)
            .setStyle(Notification.BigTextStyle().bigText(m.texto))
            .setContentIntent(abrir).setAutoCancel(true).build()
        try { c.getSystemService(NotificationManager::class.java).notify(44, n) } catch (_: SecurityException) {}
    }
}

/** Espera (con notificación visible) las respuestas de la Viernes de la nube; pregunta a GitHub cada 15 s. */
class BuzonService : Service() {
    companion object {
        private const val ID = 8
        fun vigilar(c: Context) {
            try { c.startForegroundService(Intent(c, BuzonService::class.java)) } catch (e: Exception) {
                android.util.Log.w("Viernes", "buzón: no pude vigilar: $e")
            }
        }
    }

    @Volatile private var vigilando = false
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startForeground(ID, Avisos.trabajando(this, "${Config.N} en la nube está en ello… (un par de minutos)"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!vigilando) {
            vigilando = true
            thread {
                try {
                    Thread.sleep(30_000) // la nube tarda al menos un rato en arrancar
                    while (true) {
                        val pend = Buzon.pendientes(this)
                        if (pend.isEmpty()) break
                        pend.forEach { (id, info) -> Buzon.revisar(this, id, info) }
                        if (Buzon.pendientes(this).isEmpty()) break
                        Thread.sleep(15_000)
                    }
                } catch (_: Exception) { }
                vigilando = false
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
        return START_NOT_STICKY
    }
}
