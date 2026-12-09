package com.viernes.esfera

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Escribir a Viernes: la misma Viernes de la esfera, pero por texto. Te sigue contestando en voz alta
 * (se puede silenciar arriba). Los documentos que te prepara salen como tarjetas para abrirlos y compartirlos.
 * Extra "texto": empieza con algo ya escrito (p. ej. «Sobre guiones/x.md: »).
 */
class ChatActivity : Activity() {
    companion object { @Volatile var abierta = false }

    private lateinit var tema: Tema
    private lateinit var lista: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var entrada: EditText
    private lateinit var enviar: Button
    private lateinit var botonVoz: TextView
    private var voz: TextToSpeech? = null
    private var vozLista = false
    private var vistos = setOf<String>()
    private var pensando = false
    private val ui = Handler(Looper.getMainLooper())
    private val alCambiar: () -> Unit = { ui.post { pintar(true) } }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tema = Tema.actual(this); tema.barras(this); tema.teclado(this)

        val atras = TextView(this).apply {
            text = "‹"; textSize = 30f; setTextColor(tema.texto); setPadding(dp(4), 0, dp(16), dp(4))
            contentDescription = "Volver"; setOnClickListener { finish() }
        }
        val titulo = TextView(this).apply {
            text = "${Config.N}"; textSize = 24f; setTextColor(tema.texto); typeface = tema.titulo
        }
        botonVoz = TextView(this).apply {
            textSize = 22f; setPadding(dp(12), dp(4), dp(4), dp(4))
            setOnClickListener {
                Config.guardarVozEnChat(this@ChatActivity, !Config.vozEnChat(this@ChatActivity))
                if (!Config.vozEnChat(this@ChatActivity)) voz?.stop()
                pintarVoz()
            }
        }
        pintarVoz()
        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(10))
            addView(atras)
            addView(titulo, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(botonVoz)
        }

        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(4), dp(14), dp(12)) }
        scroll = ScrollView(this).apply { addView(lista); isFillViewport = true }

        entrada = EditText(this).apply {
            hint = "Escríbele a ${Config.N}…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 6; imeOptions = EditorInfo.IME_ACTION_SEND
            tema.estilizar(this)
            intent.getStringExtra("texto")?.let { setText(it); setSelection(it.length) }
        }
        enviar = Button(this).apply {
            text = "Enviar"; tema.estilizar(this, principal = true)
            setOnClickListener { mandar() }
        }
        val hablar = Button(this).apply {
            text = "🎙"; tema.estilizar(this, principal = false); contentDescription = "Hablar con la esfera"
            setOnClickListener { startActivity(Intent(this@ChatActivity, HablarActivity::class.java)); finish() }
        }
        val abajo = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM
            setPadding(dp(12), dp(8), dp(12), dp(14))
            addView(hablar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            addView(entrada, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(enviar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        }

        // Atajos: lo que puede hacer, a un toque (así nadie tiene que adivinar)
        val atajos = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), dp(4), dp(12), 0)
                listOf("🔦 Linterna" to "enciende la linterna", "🌤 El tiempo" to "qué tiempo hace",
                    "▶️ Música" to "pon música lo-fi en YouTube", "⏸ Pausa" to "pausa la música",
                    "⏰ Alarma 7:00" to "pon una alarma a las 7", "⏱ 10 min" to "temporizador de 10 minutos",
                    "📅 ¿Qué tengo hoy?" to "qué tengo hoy", "😂 Chiste" to "cuéntame un chiste",
                    "💬 ¿Qué sabes hacer?" to "qué sabes hacer"
                ).forEach { (etiqueta, orden) ->
                    addView(TextView(context).apply {
                        text = etiqueta; textSize = 14f; setTextColor(tema.texto)
                        background = tema.caja(context, tema.tarjeta, 999, tema.borde)
                        setPadding(dp(14), dp(8), dp(14), dp(8)); isClickable = true
                        setOnClickListener { entrada.setText(orden); mandar() }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
                }
            })
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(tema.fondo)
            addView(barra)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(atajos)
            addView(abajo)
        })

        voz = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                if (voz!!.setLanguage(Locale("es", "MX")) < 0) voz!!.setLanguage(Locale("es", "ES"))
                vozLista = true
            }
        }
        vistos = Charla.todos(this).map { it.id }.toSet()
        pintar(false)
        if (!Cerebro.conCerebro(this))
            avisoSistema("Estoy en modo solo móvil: te ayudo con lo básico. Para más, conéctame a tu ordenador en Ajustes.")
    }

    override fun onResume() { super.onResume(); abierta = true; Charla.escuchar(alCambiar); pintar(true) }
    override fun onPause() { super.onPause(); abierta = false; Charla.dejar(alCambiar) }
    override fun onDestroy() { voz?.shutdown(); ui.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun pintarVoz() {
        val on = Config.vozEnChat(this)
        botonVoz.text = if (on) "🔊" else "🔇"
        botonVoz.contentDescription = if (on) "Voz encendida" else "Voz apagada"
    }

    private fun avisoSistema(t: String) {
        lista.addView(TextView(this).apply {
            text = t; textSize = 13f; setTextColor(tema.suave); gravity = Gravity.CENTER; setPadding(dp(8), dp(12), dp(8), dp(12))
        })
    }

    /** Repinta la conversación; si hay respuestas nuevas de Viernes, las lee en voz alta. */
    private fun pintar(leerNuevas: Boolean) {
        val todos = Charla.todos(this)
        val nuevas = todos.filter { it.id !in vistos && !it.deMi }
        vistos = todos.map { it.id }.toSet()
        lista.removeAllViews()
        if (todos.isEmpty()) avisoSistema(if (Cerebro.conCerebro(this)) "Escríbeme lo que quieras: una pregunta, un guion, un correo…\nSi es algo largo, te lo dejo como documento para que lo revises y lo compartas." else "Pídeme cosas del móvil: «enciende la linterna», «pon lo-fi en YouTube», «alarma a las 7», «abre WhatsApp»…")
        todos.forEach { burbuja(it) }
        if (pensando) lista.addView(TextView(this).apply { text = "${Config.N} está pensando…"; textSize = 13f; setTextColor(tema.suave); setPadding(dp(6), dp(6), 0, 0) })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        if (leerNuevas) nuevas.lastOrNull()?.let { m -> decir(m.texto) }
    }

    private fun burbuja(m: Charla.Mensaje) {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tema.caja(context, if (m.deMi) tema.botonFondo else tema.tarjeta, 18, if (m.deMi) null else tema.borde)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        caja.addView(TextView(this).apply {
            text = m.texto; textSize = 15.5f; setTextIsSelectable(true); setLineSpacing(0f, 1.15f)
            setTextColor(if (m.deMi) tema.botonTexto else tema.texto)
        })
        if (m.esperando) caja.addView(TextView(this).apply {
            text = "⏳ En la nube, en un par de minutos te contesto"; textSize = 12f
            setTextColor(if (m.deMi) tema.botonTexto and 0x00FFFFFF or (0xB0 shl 24) else tema.suave); setPadding(0, dp(6), 0, 0)
        })
        m.docs.forEach { d ->
            caja.addView(TextView(this).apply {
                text = "📄  ${d.nombre}"; textSize = 14.5f; setTextColor(tema.texto)
                background = tema.caja(context, tema.fondo, 12, tema.borde)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener { DocumentoActivity.abrir(this@ChatActivity, d) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val fila = LinearLayout(this).apply {
            gravity = if (m.deMi) Gravity.END else Gravity.START
            setPadding(if (m.deMi) dp(48) else 0, dp(5), if (m.deMi) 0 else dp(36), dp(5))
            addView(caja, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        lista.addView(fila, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun mandar() {
        val t = entrada.text.toString().trim()
        if (t.isEmpty() || pensando) return
        entrada.setText("")
        voz?.stop()
        val id = Charla.nuevoId()
        vistos = vistos + id
        pensando = true; enviar.isEnabled = false
        Charla.agregar(this, Charla.Mensaje(id, true, t))
        val app = applicationContext
        thread {
            // Primero, lo que el móvil sabe hacer solo (linterna, YouTube, apps, alarmas…), igual que la esfera
            val ordenes = Acciones.ordenes(this, t)
            if (ordenes.isNotEmpty()) {
                val hechos = ordenes.map { Acciones.hacer(this, it) }
                ui.post {
                    pensando = false; enviar.isEnabled = true
                    val dicho = hechos.joinToString(" ") { it.texto }
                    Charla.agregar(app, Charla.Mensaje(Charla.nuevoId(), false, dicho))
                    hechos.mapNotNull { it.abrir }.forEach { Acciones.abrir(this, it) }
                }
                return@thread
            }
            val r = Cerebro.preguntar(app, t, id)
            ui.post {
                pensando = false; enviar.isEnabled = true
                when (r) {
                    is Cerebro.Respuesta.Ok -> respuesta(r.texto)
                    is Cerebro.Respuesta.EnLaNube -> {
                        Charla.agregar(app, Charla.Mensaje(Charla.nuevoId(), false, Cerebro.A_LA_NUBE))
                        Charla.esperando(app, id)
                    }
                    is Cerebro.Respuesta.Error -> Charla.agregar(app, Charla.Mensaje(Charla.nuevoId(), false, r.texto))
                }
            }
        }
    }

    /** Respuesta del Mac (o de la API): puede traer documentos o encargos para el móvil. */
    private fun respuesta(texto: String) {
        Regex("\\[\\[APP:\\s*(.*?)]]").find(texto)?.let { m ->
            val app = Apps.buscar(this, m.groupValues[1].trim())
            Charla.agregar(this, Charla.Mensaje(Charla.nuevoId(), false, if (app == null) "No encuentro esa app en tu móvil." else "Te abro ${app.first}."))
            app?.let { startActivity(it.second) }
            return
        }
        Regex("\\[\\[YOUTUBE:\\s*(.*?)]]").find(texto)?.let { m ->
            val q = m.groupValues[1].trim()
            Charla.agregar(this, Charla.Mensaje(Charla.nuevoId(), false, "Te pongo $q en YouTube."))
            thread { Youtube.primerVideo(q)?.let { u -> ui.post { startActivity(Intent(Intent.ACTION_VIEW, u)) } } }
            return
        }
        Regex("\\[\\[EVENTO:\\s*(.*?)]]").find(texto)?.let { m ->
            val e = Etiquetas.evento(m.groupValues[1])
            val dicho = when {
                e == null -> "No he entendido bien la fecha. ¿Me lo dices otra vez?"
                !Calendario.permisoEscribir(this) -> {
                    requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR), 32)
                    "Dame permiso para escribir en tu calendario y vuelve a pedírmelo."
                }
                else -> {
                    val ok = try { Calendario.apuntar(this, e.titulo, e.inicio, e.minutos, e.todoElDia) != null } catch (_: Exception) { false }
                    if (ok) "Apuntado: ${e.titulo}, ${Calendario.cuando(e.inicio, e.todoElDia)}." else "No consigo apuntarlo en tu calendario."
                }
            }
            Charla.agregar(this, Charla.Mensaje(Charla.nuevoId(), false, dicho))
            return
        }
        val (limpio, docs) = Etiquetas.docs(texto)
        Charla.agregar(this, Charla.Mensaje(Charla.nuevoId(), false, limpio.ifBlank { "Listo." }, docs))
    }

    private fun decir(t: String) {
        if (!Config.vozEnChat(this) || !vozLista) return
        val trozos = Etiquetas.trocear(Etiquetas.paraVoz(t), minOf(250, TextToSpeech.getMaxSpeechInputLength() - 1))
        trozos.forEachIndexed { i, trozo ->
            voz?.speak(trozo, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "chat-$i")
        }
    }
}
