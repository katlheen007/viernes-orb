package com.viernes.esfera

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.provider.OpenableColumns
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/**
 * Trabajo en segundo plano (con notificación visible):
 *  - SUBIR: manda al Mac los vídeos/fotos compartidos con Viernes.
 *  - VIGILAR: mientras el Mac tenga encargos en curso, pregunta cada 20 s y notifica cuando terminan.
 */
class TrabajoService : Service() {
    companion object {
        const val SUBIR = "subir"; const val VIGILAR = "vigilar"
        private const val ID = 7
        fun vigilar(c: Context) {
            try { c.startForegroundService(Intent(c, TrabajoService::class.java).setAction(VIGILAR)) } catch (_: Exception) {}
        }
    }

    @Volatile private var subiendo = false
    @Volatile private var vigilando = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startForeground(ID, Avisos.trabajando(this, "${Config.N} está trabajando…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        when (i?.action) {
            SUBIR -> {
                val uris = buildList {
                    i.clipData?.let { cd -> for (k in 0 until cd.itemCount) add(cd.getItemAt(k).uri) }
                    if (isEmpty()) i.data?.let { add(it) }
                }
                if (uris.isNotEmpty() && !subiendo) { subiendo = true; thread { subir(uris); subiendo = false; terminarSiNada() } }
            }
            else -> if (!vigilando) { vigilando = true; thread { vigilar(); vigilando = false; terminarSiNada() } }
        }
        if (!subiendo && !vigilando) terminarSiNada()
        return START_NOT_STICKY
    }

    private fun terminarSiNada() {
        if (!subiendo && !vigilando) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    }

    private fun actualizar(texto: String, progreso: Int = -1) {
        getSystemService(android.app.NotificationManager::class.java).notify(ID, Avisos.trabajando(this, texto, progreso))
    }

    private fun subir(uris: List<Uri>) {
        val subidos = mutableListOf<String>()
        for ((n, uri) in uris.withIndex()) {
            var nombre = "video.mp4"; var tam = -1L
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) {
                    cur.getString(0)?.let { nombre = it }
                    if (!cur.isNull(1)) tam = cur.getLong(1)
                }
            }
            val etiqueta = if (uris.size > 1) "(${n + 1}/${uris.size}) " else ""
            try {
                // si no sabemos el tamaño, primero lo copiamos aquí
                var origen: () -> java.io.InputStream = { contentResolver.openInputStream(uri)!! }
                if (tam <= 0) {
                    val tmp = java.io.File(cacheDir, "subida.tmp")
                    origen().use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                    tam = tmp.length(); origen = { tmp.inputStream() }
                }
                val con = URL(Config.url(this) + "/subir").openConnection() as HttpURLConnection
                con.requestMethod = "POST"; con.doOutput = true
                con.connectTimeout = 8000; con.readTimeout = 120_000
                con.setFixedLengthStreamingMode(tam)
                con.setRequestProperty("Authorization", "Bearer " + Config.token(this))
                con.setRequestProperty("X-Nombre", URLEncoder.encode(nombre, "UTF-8"))
                con.setRequestProperty("Content-Type", "application/octet-stream")
                var enviado = 0L; var ultimo = -1
                origen().use { inp ->
                    con.outputStream.use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val r = inp.read(buf); if (r < 0) break
                            out.write(buf, 0, r); enviado += r
                            val pct = (enviado * 100 / tam).toInt()
                            if (pct != ultimo) { ultimo = pct; actualizar("${etiqueta}Enviando «$nombre» a tu ordenador… $pct %", pct) }
                        }
                    }
                }
                if (con.responseCode == 200) {
                    subidos += org.json.JSONObject(con.inputStream.bufferedReader().readText()).optString("nombre", nombre)
                } else Avisos.avisar(this, "No pude enviar «$nombre»", "Tu ordenador ha respondido con un error (${con.responseCode}).")
            } catch (e: Exception) {
                Avisos.avisar(this, "No pude enviar «$nombre»", "No encuentro tu ordenador o se cortó la conexión. ¿Está encendido y con Tailscale?")
            }
            java.io.File(cacheDir, "subida.tmp").delete()
        }
        if (subidos.isNotEmpty()) {
            val lista = subidos.joinToString(", ")
            Avisos.avisar(this, "📥 En tu ordenador", "$lista ya está en Entrada. Toca la esfera y dime qué hago con ${if (subidos.size > 1) "ellos" else "él"}.")
        }
    }

    private fun vigilar() {
        // hasta 3 h; si el Mac no responde 15 veces seguidas (5 min), lo dejo
        var fallos = 0; val fin = System.currentTimeMillis() + 3 * 3600_000L
        actualizar("${Config.N} está preparando tu vídeo para CapCut…")
        while (System.currentTimeMillis() < fin) {
            val enCurso = Avisos.revisar(this)
            if (enCurso == 0) return
            if (enCurso < 0) { if (++fallos >= 15) return } else fallos = 0
            Thread.sleep(20_000)
        }
    }
}
