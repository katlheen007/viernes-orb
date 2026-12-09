package com.viernes.esfera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Se abre al tocar el widget: escucha, manda lo dicho al Mac y lee la respuesta en voz alta.
 * Toca la esfera para volver a hablar (o para callarla). Toca fuera para cerrar.
 */
class HablarActivity : Activity() {
    companion object { @Volatile var abierta = false }
    /** Mientras se pide la huella/PIN la pantalla pierde el foco: no hay que cerrarse por eso. */
    private var esperandoDesbloqueo = false
    private lateinit var orbe: OrbeView
    private lateinit var texto: TextView
    private lateinit var botonClaude: Button
    private var oyente: SpeechRecognizer? = null
    private var voz: TextToSpeech? = null
    private var vozLista = false
    private var pendienteDeDecir: String? = null
    private var reEscuchar = false
    /** Vídeo de YouTube que se abre cuando termine de decir "te pongo…" (si se abre antes, la voz se corta). */
    private var abrirAlTerminar: android.net.Uri? = null
    private var abrirAppAlTerminar: Intent? = null
    /** Documento que se abre cuando termine de decir «te dejé el guion…». */
    private var abrirDocAlTerminar: Etiquetas.Doc? = null
    /** Id (en la conversación) de la última pregunta hablada. */
    private var preguntaId = ""
    /** Id del último trozo de la respuesta: solo cuando acaba ese, ha terminado de hablar. */
    private var ultimoTrozo = ""
    private val ui = Handler(Looper.getMainLooper())
    private val cerrarSolo = Runnable { finish() }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        abierta = true
        Escucha.pausar(this) // el detector de «Oye Viernes» suelta el micro mientras hablamos
        getSystemService(android.app.NotificationManager::class.java).cancel(43)
        if (intent.getBooleanExtra("porVoz", false)) { setShowWhenLocked(true); setTurnScreenOn(true) }
        // que la pantalla no se apague a mitad de una respuesta larga (eso la cortaba)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        orbe = OrbeView(this).apply {
            paleta = Config.color(this@HablarActivity); setOnClickListener { tocarEsfera() }
            // mantener pulsada la esfera → escribir en vez de hablar (la esfera se ve igual)
            setOnLongClickListener { voz?.stop(); oyente?.cancel(); startActivity(Intent(this@HablarActivity, ChatActivity::class.java)); finish(); true }
        }
        texto = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 17f; gravity = Gravity.CENTER
            setPadding(dp(24), dp(8), dp(24), dp(8))
            setShadowLayer(6f, 0f, 1f, Color.BLACK)
            maxLines = 9; movementMethod = android.text.method.ScrollingMovementMethod()
        }
        botonClaude = Button(this).apply {
            text = "Abrir Claude"; visibility = View.GONE
            setOnClickListener { abrirClaude() }
        }
        val columna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(orbe, LinearLayout.LayoutParams(dp(280), dp(280)))
            addView(texto, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(botonClaude, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            setOnClickListener { } // que tocar el texto no cierre
        }
        val raiz = FrameLayout(this).apply {
            addView(columna, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            setOnClickListener { finish() } // tocar fuera cierra
        }
        setContentView(raiz)

        voz = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val v = voz!!
                if (v.setLanguage(Locale("es", "MX")) < 0) v.setLanguage(Locale("es", "ES"))
                v.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { if (id == ultimoTrozo) ui.post { terminoDeHablar() } }
                    @Deprecated("") override fun onError(id: String?) { if (id == ultimoTrozo) ui.post { terminoDeHablar() } }
                })
                vozLista = true
                pendienteDeDecir?.let { pendienteDeDecir = null; decir(it) }
            }
        }

        if (!Config.bienvenidaHecha(this)) {
            startActivity(Intent(this, BienvenidaActivity::class.java)); finish(); return
        }
        // Con el móvil bloqueado, primero tu huella o PIN: nadie puede preguntarle cosas a tu Mac sin desbloquear.
        val bloqueo = getSystemService(android.app.KeyguardManager::class.java)
        if (bloqueo.isKeyguardLocked) {
            texto.text = "Desbloquea el móvil para hablar conmigo 🔒"
            esperandoDesbloqueo = true
            bloqueo.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { esperandoDesbloqueo = false; empezar() }
                override fun onDismissCancelled() { finish() }
                override fun onDismissError() { finish() }
            })
        } else empezar()
    }

    private fun empezar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1)
        } else escuchar()
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) escuchar()
        else { texto.text = "Necesito el micrófono para oírte."; ui.postDelayed(cerrarSolo, 3000) }
    }

    private fun tocarEsfera() {
        when (orbe.estado) {
            OrbeView.Estado.HABLANDO -> { voz?.stop(); escuchar() }
            OrbeView.Estado.ESCUCHANDO -> oyente?.stopListening()
            OrbeView.Estado.PENSANDO -> {}
            OrbeView.Estado.REPOSO -> escuchar()
        }
    }

    private fun escuchar() {
        ui.removeCallbacks(cerrarSolo)
        botonClaude.visibility = View.GONE
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { texto.text = "Este móvil no tiene reconocimiento de voz."; return }
        oyente?.destroy()
        oyente = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(b: Bundle?) { orbe.estado = OrbeView.Estado.ESCUCHANDO; texto.text = "Te escucho…" }
                override fun onRmsChanged(db: Float) { orbe.nivel = ((db + 2f) / 12f).coerceIn(0f, 1f) }
                override fun onPartialResults(r: Bundle?) {
                    r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) texto.text = it }
                }
                override fun onResults(r: Bundle?) {
                    val dicho = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (dicho.isBlank()) quieta("No te he oído. Toca la esfera para probar otra vez.") else pensar(dicho)
                }
                override fun onError(e: Int) {
                    quieta(if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                        "No te he oído. Toca la esfera para probar otra vez." else "El micrófono ha fallado. Toca la esfera para reintentar.")
                }
                override fun onBeginningOfSpeech() {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            })
        }
    }

    /** Órdenes sobre la propia esfera (color, estilo): se hacen aquí mismo, sin el Mac. */
    private fun ordenLocal(dicho: String): Boolean {
        val orden = Ordenes.entender(dicho, Config.color(this))
        Log.i("Viernes", "oído: \"$dicho\" → ${orden ?: "al Mac"}")
        if (orden == null) return false
        texto.text = "“$dicho”"
        reEscuchar = false
        when (orden) {
            is Ordenes.Orden.Color -> {
                val nombre = Config.COLORES.first { it.first == orden.clave }.second.lowercase()
                Config.guardarColor(this, orden.clave)
                orbe.paleta = orden.clave; orbe.invalidate()
                EsferaWidget.refrescar(this)
                decir("Listo, ahora soy $nombre.")
            }
            is Ordenes.Orden.Musica -> {
                orbe.estado = OrbeView.Estado.PENSANDO
                thread {
                    val uri = Youtube.primerVideo(orden.busqueda)
                    Log.i("Viernes", "YouTube: $uri")
                    ui.post {
                        if (isFinishing) return@post
                        if (uri == null) { decir("No consigo llegar a YouTube. ¿Tienes internet?"); return@post }
                        abrirAlTerminar = uri
                        decir("Te pongo ${orden.busqueda} en YouTube.")
                    }
                }
            }
            is Ordenes.Orden.App -> {
                val app = Apps.buscar(this, orden.nombre)
                if (app == null) decir("No encuentro ninguna app que se llame ${orden.nombre} en tu móvil.")
                else { abrirAppAlTerminar = app.second; decir("Te abro ${app.first}.") }
            }
            is Ordenes.Orden.Hora -> {
                val f = java.text.SimpleDateFormat("H:mm", java.util.Locale("es")).format(java.util.Date())
                decir("Son las $f.")
            }
            is Ordenes.Orden.Fecha -> {
                val f = java.text.SimpleDateFormat("EEEE d 'de' MMMM", java.util.Locale("es")).format(java.util.Date())
                decir("Hoy es $f.")
            }
            is Ordenes.Orden.Agenda -> {
                if (!Calendario.permiso(this)) {
                    requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 31)
                    decir("Dame permiso para ver tu calendario y vuelve a preguntármelo.")
                } else decir(try { Calendario.resumen(this, orden.desdeDias, orden.dias) }
                    catch (e: Exception) { Log.w("Viernes", "calendario: $e"); "No consigo leer tu calendario." })
            }
            is Ordenes.Orden.Apuntar -> apuntarEvento(orden.evento)
            is Ordenes.Orden.DeshacerEvento -> {
                if (!Calendario.permisoEscribir(this)) { decir("No he apuntado nada todavía."); return true }
                val t = try { Calendario.deshacer(this) } catch (e: Exception) { null }
                decir(if (t != null) "Hecho, he quitado «$t» del calendario." else "No encuentro nada reciente que quitar.")
            }
            is Ordenes.Orden.Linterna -> {
                val ok = try {
                    val cm = getSystemService(android.hardware.camera2.CameraManager::class.java)
                    val id = cm.cameraIdList.first {
                        cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    }
                    cm.setTorchMode(id, orden.encender); true
                } catch (e: Exception) { Log.w("Viernes", "linterna: $e"); false }
                decir(if (!ok) "No consigo usar la linterna." else if (orden.encender) "Linterna encendida." else "Linterna apagada.")
            }
            is Ordenes.Orden.Alarma -> {
                val ok = abrirReloj(Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                    .putExtra(android.provider.AlarmClock.EXTRA_HOUR, orden.hora)
                    .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, orden.minuto)
                    .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true))
                decir(if (ok) "Listo, alarma a las ${orden.hora}:${"%02d".format(orden.minuto)}." else "No encuentro la app del reloj.")
            }
            is Ordenes.Orden.Temporizador -> {
                val ok = abrirReloj(Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                    .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, orden.segundos)
                    .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true))
                val s = orden.segundos
                val cuanto = when {
                    s >= 3600 && s % 3600 == 0 -> "${s / 3600} ${if (s == 3600) "hora" else "horas"}"
                    s >= 60 && s % 60 == 0 -> "${s / 60} ${if (s == 60) "minuto" else "minutos"}"
                    else -> "$s segundos"
                }
                decir(if (ok) "Temporizador de $cuanto en marcha." else "No encuentro la app del reloj.")
            }
            is Ordenes.Orden.Estilo -> {
                val nombre = Tema.TODOS.first { it.clave == orden.clave }.nombre
                Tema.guardar(this, orden.clave)
                decir("Hecho, me pongo en estilo $nombre. Lo verás la próxima vez que me abras.")
            }
            // las habilidades nuevas se hacen igual que en el chat
            else -> {
                orbe.estado = OrbeView.Estado.PENSANDO
                thread {
                    val h = Acciones.hacer(this, orden)
                    ui.post {
                        if (isFinishing) return@post
                        h.abrir?.let { abrirAppAlTerminar = it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        decir(h.texto)
                    }
                }
            }
        }
        return true
    }

    private fun pensar(dicho: String) {
        if (ordenLocal(dicho)) return
        // Modo solo móvil: contesta ella misma (sin «tu ordenador no contesta»)
        if (!Cerebro.conCerebro(applicationContext)) {
            Charla.agregar(applicationContext, Charla.Mensaje(Charla.nuevoId(), true, dicho))
            responder(Cerebro.local(applicationContext, dicho)); return
        }
        orbe.estado = OrbeView.Estado.PENSANDO
        texto.text = "“$dicho”"
        preguntaId = Charla.nuevoId()
        Charla.agregar(applicationContext, Charla.Mensaje(preguntaId, true, dicho))
        thread {
            val r = Mac.preguntar(applicationContext, dicho)
            ui.post {
                if (isFinishing) return@post
                when (r) {
                    is Mac.Resultado.Ok -> {
                        responder(r.texto)
                        // ¿hay algún encargo (vídeo para CapCut) en marcha? → vigilarlo para avisar al terminar
                        val app = applicationContext
                        thread { if (Avisos.revisar(app) > 0) runOnUiThread { TrabajoService.vigilar(app) } }
                    }
                    is Mac.Resultado.Error -> {
                        Log.i("Viernes", "Mac: ${r.texto}")
                        reEscuchar = false
                        val m = if (r.texto == Mac.DORMIDA) Ordenes.musicaSinMac(dicho) else null
                        if (m != null) { ordenLocal("pon musica " + m.busqueda); return@post }
                        // Plan B: sin Mac, pregunta directamente a Claude por internet (si hay clave en Ajustes)
                        if (r.texto == Mac.DORMIDA && Nube.lista(applicationContext)) { pensarSinMac(dicho); return@post }
                        // Plan C (gratis): la Viernes de la nube por GitHub; contesta en un par de minutos con una notificación
                        if (r.texto == Mac.DORMIDA && Github.listo(applicationContext)) { mandarALaNube(dicho); return@post }
                        if (r.texto == Mac.DORMIDA) botonClaude.visibility = View.VISIBLE
                        decir(r.texto)
                    }
                }
            }
        }
    }

    private fun apuntarEvento(e: Fechas.Evento) {
        if (!Calendario.permisoEscribir(this)) {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR), 32)
            decir("Dame permiso para escribir en tu calendario y vuelve a pedírmelo.")
            return
        }
        val id = try { Calendario.apuntar(this, e.titulo, e.inicio, e.minutos, e.todoElDia) }
            catch (x: Exception) { Log.w("Viernes", "apuntar: $x"); null }
        decir(if (id == null) "No consigo apuntarlo en tu calendario."
            else "Apuntado: ${e.titulo}, ${Calendario.cuando(e.inicio, e.todoElDia)}. Si está mal, dime «borra el último evento».")
    }

    /** [[EVENTO: título | AAAA-MM-DD HH:MM | minutos]] o [[EVENTO: título | AAAA-MM-DD]] (todo el día), del cerebro. */
    private fun eventoDelCerebro(tag: String): Fechas.Evento? {
        val partes = tag.split("|").map { it.trim() }
        if (partes.size < 2 || partes[0].isEmpty()) return null
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[ T](\\d{1,2}):(\\d{2}))?$").find(partes[1]) ?: return null
        val c = java.util.Calendar.getInstance().apply {
            clear(); set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt())
            if (m.groupValues[4].isNotEmpty()) { set(java.util.Calendar.HOUR_OF_DAY, m.groupValues[4].toInt()); set(java.util.Calendar.MINUTE, m.groupValues[5].toInt()) }
        }
        val minutos = partes.getOrNull(2)?.toIntOrNull()?.coerceIn(5, 24 * 60) ?: 60
        return Fechas.Evento(partes[0], c, m.groupValues[4].isEmpty(), minutos)
    }

    /** Respuesta del cerebro (Mac o nube): puede traer un encargo para el móvil, [[YOUTUBE: …]] o [[APP: …]]. */
    private fun responder(texto: String) {
        Regex("\\[\\[EVENTO:\\s*(.*?)]]").find(texto)?.let { m ->
            val e = eventoDelCerebro(m.groupValues[1])
            if (e != null) apuntarEvento(e) else decir("No he entendido bien la fecha. ¿Me lo dices otra vez?")
            return
        }
        Regex("\\[\\[YOUTUBE:\\s*(.*?)]]").find(texto)?.let { ordenLocal("pon musica " + it.groupValues[1].trim().ifEmpty { "musica" }); return }
        Regex("\\[\\[APP:\\s*(.*?)]]").find(texto)?.let { ordenLocal("abre " + it.groupValues[1].trim()); return }
        val (limpio, docs) = Etiquetas.docs(texto)
        Charla.agregar(applicationContext, Charla.Mensaje(Charla.nuevoId(), false, limpio.ifBlank { "Listo." }, docs))
        if (docs.isNotEmpty()) { abrirDocAlTerminar = docs.first(); reEscuchar = false; decir(Etiquetas.paraVoz(limpio).ifBlank { "Te lo dejé listo." }); return }
        reEscuchar = limpio.trimEnd().endsWith("?"); decir(limpio)
    }

    private fun mandarALaNube(dicho: String) {
        orbe.estado = OrbeView.Estado.PENSANDO
        val app = applicationContext
        val id = preguntaId
        thread {
            val ok = Buzon.enviar(app, dicho, id)
            ui.post {
                if (isFinishing) return@post
                reEscuchar = false
                if (ok) {
                    Charla.esperando(app, id)
                    Charla.agregar(app, Charla.Mensaje(Charla.nuevoId(), false, Cerebro.A_LA_NUBE))
                    decir(Cerebro.A_LA_NUBE)
                } else { botonClaude.visibility = View.VISIBLE; decir("Tu ordenador no contesta y no consigo llegar a la nube. ¿Tienes internet?") }
            }
        }
    }

    private fun abrirReloj(i: Intent) = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
        catch (e: Exception) { Log.w("Viernes", "reloj: $e"); false }

    private fun pensarSinMac(dicho: String) {
        orbe.estado = OrbeView.Estado.PENSANDO
        thread {
            val r = Nube.preguntar(applicationContext, dicho)
            ui.post {
                if (isFinishing) return@post
                when (r) {
                    is Mac.Resultado.Ok -> responder(r.texto)
                    is Mac.Resultado.Error -> { reEscuchar = false; botonClaude.visibility = View.VISIBLE; decir(r.texto) }
                }
            }
        }
    }

    private fun decir(t: String) {
        texto.text = t
        texto.scrollTo(0, 0)
        if (!vozLista) { pendienteDeDecir = t; return }
        orbe.estado = OrbeView.Estado.HABLANDO
        // Se lee por frases en cola: los textos largos de una sola vez a veces se cortaban.
        val trozos = trocear(t)
        ultimoTrozo = "viernes-${trozos.size - 1}"
        trozos.forEachIndexed { i, trozo ->
            voz?.speak(trozo, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "viernes-$i")
        }
    }

    /** Parte el texto en frases y las junta en trozos de hasta ~250 caracteres. */
    private fun trocear(t: String): List<String> {
        val maximo = minOf(250, TextToSpeech.getMaxSpeechInputLength() - 1)
        val frases = t.trim().split(Regex("(?<=[.!?…;:])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val trozos = mutableListOf<String>()
        val actual = StringBuilder()
        for (f in frases) {
            // una frase larguísima sin puntos: se corta por comas o espacios
            var resto = f
            while (resto.length > maximo) {
                val corte = resto.lastIndexOf(", ", maximo).takeIf { it > maximo / 2 } ?: resto.lastIndexOf(' ', maximo).takeIf { it > 0 } ?: maximo
                if (actual.isNotEmpty()) { trozos += actual.toString(); actual.clear() }
                trozos += resto.substring(0, corte + 1).trim()
                resto = resto.substring(corte + 1).trim()
            }
            if (actual.isNotEmpty() && actual.length + 1 + resto.length > maximo) { trozos += actual.toString(); actual.clear() }
            if (resto.isNotEmpty()) { if (actual.isNotEmpty()) actual.append(' '); actual.append(resto) }
        }
        if (actual.isNotEmpty()) trozos += actual.toString()
        return trozos.ifEmpty { listOf(t) }
    }

    private fun terminoDeHablar() {
        if (isFinishing) return
        abrirAlTerminar?.let { abrirAlTerminar = null; abrirYoutube(it); return }
        abrirAppAlTerminar?.let { abrirAppAlTerminar = null; Log.i("Viernes", "abriendo app ${it.`package`}"); startActivity(it); finish(); return }
        abrirDocAlTerminar?.let { abrirDocAlTerminar = null; DocumentoActivity.abrir(this, it); finish(); return }
        if (reEscuchar) { reEscuchar = false; escuchar() }
        else quieta(null)
    }

    /** Se queda en reposo; si no la tocas en 20 s, se cierra sola. */
    private fun quieta(msg: String?) {
        orbe.estado = OrbeView.Estado.REPOSO
        msg?.let { texto.text = it }
        ui.removeCallbacks(cerrarSolo)
        ui.postDelayed(cerrarSolo, 20_000)
    }

    private fun abrirYoutube(uri: android.net.Uri) {
        Log.i("Viernes", "abriendo YouTube $uri")
        val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(i.setPackage("com.google.android.youtube")) }
        catch (e: android.content.ActivityNotFoundException) { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        finish()
    }

    private fun abrirClaude() {
        val i = packageManager.getLaunchIntentForPackage("com.anthropic.claude")
        if (i != null) { startActivity(i); finish() } else texto.text = "No encuentro la app de Claude."
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing || esperandoDesbloqueo) return
        // Si se va a otra app, que se calle y se cierre: nada de quedarse escuchando en segundo plano.
        voz?.stop(); oyente?.cancel(); finish()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        oyente?.destroy(); voz?.shutdown()
        abierta = false
        Escucha.reanudar(this) // vuelve a esperar «Oye Viernes»
        super.onDestroy()
    }
}
