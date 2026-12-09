package com.viernes.esfera

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.service.quicksettings.TileService
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/**
 * Escucha «Oye Viernes» / «Viernes» con Vosk (sin internet) y abre la esfera, igual que al tocar el widget.
 * Solo reconoce esas palabras: todo lo demás lo descarta como ruido. Lleva notificación fija (Android lo exige).
 */
class VozService : Service(), RecognitionListener {
    companion object {
        const val INICIAR = "iniciar"; const val PAUSAR = "pausar"; const val REANUDAR = "reanudar"
        private const val CANAL = "escucha"; private const val ID = 42
        private const val CANAL_AVISO = "oye"; private const val ID_AVISO = 43
        /** Solo estas palabras; "[unk]" se queda con todo lo demás. */
        /** «oye <nombre>» y «<nombre>» (y «viernes» de reserva, por si el nombre no está en el vocabulario). */
        fun gramatica(c: android.content.Context): String {
            val n = Escucha.palabra(c)
            val frases = linkedSetOf("oye $n", n, "oye viernes", "viernes", "[unk]")
            return org.json.JSONArray(frases.toList()).toString()
        }
    }

    private var modelo: Model? = null
    private var oido: SpeechService? = null
    private var cargando = false
    private val ui = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (!Escucha.activa(this)) { stopSelf(); return START_NOT_STICKY }
        primerPlano(if (Escucha.soloViernes(this)) "Di «Oye ${Config.N}» o «${Config.N}» para hablar" else "Di «Oye ${Config.N}» para hablar")
        when (i?.action) {
            PAUSAR -> parar()
            REANUDAR -> ui.postDelayed({ if (Escucha.activa(this) && !HablarActivity.abierta) arrancar() }, 600)
            else -> if (!HablarActivity.abierta) arrancar()
        }
        return START_STICKY
    }

    private fun primerPlano(texto: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Oye ${Config.N}", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Aviso fijo mientras ${Config.N} espera a que la llames"
        })
        val ajustes = PendingIntent.getActivity(this, 7, Intent(this, AjustesActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_noti).setContentTitle("${Config.N} te escucha")
            .setContentText(texto).setOngoing(true).setContentIntent(ajustes).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(ID, n)
    }

    private fun arrancar() {
        if (!Escucha.activa(this) || oido != null || cargando) return
        val m = modelo
        if (m == null) {
            // la primera vez copia el modelo de la app a la memoria del móvil (unos segundos)
            cargando = true
            StorageService.unpack(this, Escucha.MODELO, "modelo-voz", { nuevo ->
                cargando = false; modelo = nuevo
                if (!HablarActivity.abierta) arrancar()
            }, { e -> cargando = false; primerPlano("No puedo cargar el oído: " + (e.message ?: "error").take(60)) })
            return
        }
        try {
            oido = SpeechService(Recognizer(m, 16000f, gramatica(this)), 16000f).also { it.startListening(this) }
        } catch (e: Exception) {
            primerPlano("No puedo usar el micrófono: " + (e.message ?: "error").take(60))
        }
    }

    private fun parar() {
        try { oido?.stop(); oido?.shutdown() } catch (_: Exception) { }
        oido = null
    }

    private fun texto(json: String?, campo: String) = try { JSONObject(json ?: "").optString(campo) } catch (_: Exception) { "" }

    override fun onPartialResult(h: String?) { if (Escucha.esLlamada(this, texto(h, "partial"))) llamada() }
    override fun onResult(h: String?) { if (Escucha.esLlamada(this, texto(h, "text"))) llamada() }
    override fun onFinalResult(h: String?) {}
    override fun onError(e: Exception?) { parar(); ui.postDelayed({ if (Escucha.activa(this)) arrancar() }, 3000) }
    override fun onTimeout() { parar(); if (Escucha.activa(this)) arrancar() }

    /** Han dicho la frase: se suelta el micro y se abre la esfera (la misma pantalla que al tocar el widget). */
    private fun llamada() {
        if (oido == null) return
        parar()
        val abrir = Intent(this, HablarActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("porVoz", true)
        try { startActivity(abrir) } catch (_: Exception) { }
        // Si Android no deja abrirla sola (falta el permiso de mostrarse sobre otras apps), aviso para tocar.
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL_AVISO, "Me has llamado", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(this, 8, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(ID_AVISO, Notification.Builder(this, CANAL_AVISO)
            .setSmallIcon(R.drawable.ic_noti).setContentTitle("¿Me llamabas?").setContentText("Toca para hablar con ${Config.N}")
            .setContentIntent(pi).setAutoCancel(true).setTimeoutAfter(15_000).build())
        // si en 20 s no se ha abierto la esfera, vuelve a escuchar
        ui.postDelayed({ if (!HablarActivity.abierta && Escucha.activa(this)) arrancar() }, 20_000)
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null); parar()
        modelo?.close(); modelo = null
        TileService.requestListeningState(this, ComponentName(this, TileOyeViernes::class.java))
        super.onDestroy()
    }
}
