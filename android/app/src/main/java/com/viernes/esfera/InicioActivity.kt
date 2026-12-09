package com.viernes.esfera

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.io.File
import kotlin.concurrent.thread

/** Las secciones de «Tus cosas»: qué archivos de la carpeta VIERNES van en cada una. */
object Secciones {
    data class Seccion(val clave: String, val nombre: String, val icono: String, val entra: (String) -> Boolean)

    private val NO_WEBS = listOf("documentos/", "presentaciones/", "investigaciones/", "guiones/", "android/", "widget/", "windows/", "herramientas/", "buzon/")
    private fun basura(r: String) = r.substringAfterLast('/').let { it.startsWith(".") || it == "LEEME.md" && r.startsWith("buzon/") }

    val TODAS = listOf(
        Seccion("guiones", "Guiones", "🎬") { it.startsWith("guiones/") },
        Seccion("documentos", "Documentos", "📄") { it.startsWith("documentos/") && "/fuente/" !in it },
        Seccion("webs", "Webs", "🌐") { r -> r.endsWith(".html") && NO_WEBS.none { r.startsWith(it) } && "/datos/" !in r && "/herramientas/" !in r },
        Seccion("investigaciones", "Investigaciones", "🔎") { it.startsWith("investigaciones/") },
        Seccion("presentaciones", "Presentaciones", "📊") { it.startsWith("presentaciones/") && "/fuente/" !in it && "generador" !in it },
        Seccion("prompts", "Prompts", "✨") { it.startsWith("prompts/") },
        Seccion("referencias", "Referencias", "🖼") { it.startsWith("referencias/") },
        Seccion("memoria", "Notas y pendientes", "📝") { it == "notas.md" || it == "pendientes.md" },
    )

    private fun cache(c: Context) = File(c.filesDir, "arbol.json")

    /** La última lista de archivos que se bajó de GitHub (para verla aunque no haya internet). */
    fun guardado(c: Context): List<String> = try {
        JSONArray(cache(c).readText()).let { a -> (0 until a.length()).map { a.getString(it) } }
    } catch (_: Exception) { emptyList() }

    /** Baja la lista nueva de GitHub. Fuera del hilo principal. */
    fun actualizar(c: Context): List<String>? {
        val l = Github.arbol(c) ?: return null
        cache(c).writeText(JSONArray(l).toString())
        return l
    }

    fun de(clave: String, todos: List<String>) = TODAS.first { it.clave == clave }.let { s -> todos.filter { s.entra(it) && !basura(it) } }
}

/** Pantalla principal de la app: escribir a Viernes, hablar con la esfera y ver tus cosas. */
class InicioActivity : Activity() {
    private lateinit var tema: Tema
    private lateinit var estado: TextView
    private lateinit var secciones: LinearLayout
    private lateinit var hoy: TextView

    /** «Buenas noches, Kat» según la hora (sin IA). */
    private fun saludo(): String {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val s = when (h) { in 6..11 -> "Buenos días"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }
        val u = Config.usuario(this)
        return if (u.isBlank()) "$s 👋" else "$s, $u 👋"
    }

    /** Tarjeta «Hoy»: tu calendario de hoy y lo último que me pediste recordar. Funciona sin IA. */
    private fun pintarHoy() {
        val app = applicationContext
        thread {
            val agenda = if (Calendario.permiso(app)) try { Calendario.resumen(app, 0, 1) } catch (_: Exception) { null } else null
            val notas = Config.recuerdos(app).takeLast(2).map { "📝 " + it.substringAfter(" · ") }
            runOnUiThread {
                val partes = listOfNotNull(agenda?.let { "📅 $it" }) + notas
                hoy.text = "Hoy\n" + partes.joinToString("\n")
                hoy.visibility = if (partes.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
            }
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Config.bienvenidaHecha(this)) { startActivity(Intent(this, BienvenidaActivity::class.java)); finish(); return }
        tema = Tema.actual(this); tema.barras(this)
        estado = TextView(this).apply { textSize = 13f; setTextColor(tema.suave); setPadding(0, 0, 0, dp(20)) }
        secciones = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hoy = TextView(this).apply {
            textSize = 15f; setTextColor(tema.texto); setLineSpacing(0f, 1.25f); visibility = android.view.View.GONE
            background = tema.caja(context, tema.tarjeta, bordeColor = tema.borde); setPadding(dp(18), dp(14), dp(18), dp(14))
        }

        val escribir = Button(this).apply {
            text = "✏️  Escribir a " + Config.nombre(this@InicioActivity); tema.estilizar(this, principal = true); textSize = 17f
            minHeight = dp(58)
            setOnClickListener { startActivity(Intent(this@InicioActivity, ChatActivity::class.java)) }
        }
        val hablar = Button(this).apply {
            text = "🎙  Hablar"; tema.estilizar(this, principal = false)
            setOnClickListener { startActivity(Intent(this@InicioActivity, HablarActivity::class.java)) }
        }
        val ajustes = Button(this).apply {
            text = "⚙  Ajustes"; tema.estilizar(this, principal = false)
            setOnClickListener { startActivity(Intent(this@InicioActivity, AjustesActivity::class.java)) }
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(48), dp(22), dp(32))
            addView(TextView(context).apply { text = saludo(); textSize = 15f; setTextColor(tema.suave) })
            addView(TextView(context).apply { text = Config.nombre(context); textSize = if (tema.serifa) 38f else 32f; setTextColor(tema.texto); typeface = tema.titulo })
            addView(estado)
            addView(hoy, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
            addView(escribir, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(hablar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(ajustes, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            addView(TextView(context).apply {
                text = "Tus cosas"; textSize = 13f; setTextColor(tema.suave); setPadding(0, dp(28), 0, dp(8))
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            addView(secciones)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(tema.fondo); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        pintar(Secciones.guardado(this))
        pintarHoy()
        estado.text = "Mirando dónde estoy…"
        val app = applicationContext
        thread {
            val mac = Config.listo(app) && Mac.probar(app)
            val gh = Github.listo(app)
            val nuevos = if (gh) Secciones.actualizar(app) else null
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                estado.text = when {
                    !Cerebro.conCerebro(app) -> "● Modo básico · en Ajustes puedes darme IA o conectarme a tu ordenador"
                    Config.modo(app) == "ia" && Nube.lista(app) -> "● IA en el móvil · te contesto al momento"
                    Config.modo(app) == "ia" -> "● IA con tu Claude por la nube · tardo 1 o 2 minutos"
                    mac -> "● Con tu ordenador"
                    gh && nuevos != null -> "● Tu ordenador no contesta · te contesta ${Config.N} en la nube (tarda un par de minutos)"
                    gh -> "● Sin conexión · te enseño lo último que vi"
                    else -> "● Tu ordenador no contesta · conecta GitHub en Ajustes para que te conteste ${Config.N} en la nube"
                }
                estado.setTextColor(if (mac || Config.modo(app) == "ia" || (gh && nuevos != null)) tema.ok else tema.suave)
                nuevos?.let { pintar(it) }
            }
        }
    }

    private fun pintar(todos: List<String>) {
        secciones.removeAllViews()
        val tarjetas = mutableListOf<Triple<String, String, () -> Unit>>() // (título, subtítulo, acción)
        val recientes = Charla.documentos(this)
        if (recientes.isNotEmpty()) tarjetas += Triple("🕘  Recientes", "${recientes.size}") { CarpetaActivity.abrir(this, "recientes") }
        Secciones.TODAS.forEach { s ->
            val n = Secciones.de(s.clave, todos).size
            if (n > 0) tarjetas += Triple("${s.icono}  ${s.nombre}", "$n") { CarpetaActivity.abrir(this, s.clave) }
        }
        if (tarjetas.isEmpty()) {
            secciones.addView(TextView(this).apply {
                text = if (Github.listo(this@InicioActivity)) "Cargando tus cosas…"
                    else "Para ver aquí tus guiones, documentos y webs (aunque el ordenador esté apagado), pon tu token de GitHub en Ajustes."
                textSize = 14f; setTextColor(tema.suave); setLineSpacing(0f, 1.2f)
            })
            return
        }
        tarjetas.chunked(2).forEach { fila ->
            secciones.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                fila.forEachIndexed { i, (titulo, sub, accion) ->
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        background = tema.caja(context, tema.tarjeta, 18, tema.borde)
                        setPadding(dp(16), dp(16), dp(16), dp(16))
                        isClickable = true; isFocusable = true
                        setOnClickListener { accion() }
                        addView(TextView(context).apply { text = titulo; textSize = 15.5f; setTextColor(tema.texto); maxLines = 2 })
                        addView(TextView(context).apply { text = sub; textSize = 12f; setTextColor(tema.suave); setPadding(0, dp(4), 0, 0) })
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(10) })
                }
                if (fila.size == 1) addView(android.view.View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(10) })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
    }
}

/** Los archivos de una sección, del más nuevo al más viejo, con buscador. */
class CarpetaActivity : Activity() {
    companion object {
        fun abrir(c: Context, clave: String) = c.startActivity(Intent(c, CarpetaActivity::class.java).putExtra("seccion", clave))
    }

    private lateinit var tema: Tema
    private lateinit var lista: LinearLayout
    private var docs: List<Etiquetas.Doc> = emptyList()

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tema = Tema.actual(this); tema.barras(this); tema.teclado(this)
        val clave = intent.getStringExtra("seccion") ?: "guiones"
        val (nombre, rutas) = if (clave == "recientes") "Recientes" to Charla.documentos(this)
            else Secciones.TODAS.first { it.clave == clave }.nombre to
                Secciones.de(clave, Secciones.guardado(this)).sortedWith(compareByDescending<String> { it.substringAfterLast('/').take(10) }.thenBy { it }).map { Etiquetas.Doc(it) }
        docs = rutas

        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }
        val buscar = EditText(this).apply {
            hint = "Buscar"; tema.estilizar(this); isSingleLine = true
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { pintar(s.toString()) }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val arriba = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(40), dp(16), dp(10))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(TextView(context).apply {
                    text = "‹"; textSize = 30f; setTextColor(tema.texto); setPadding(dp(4), 0, dp(16), dp(4))
                    contentDescription = "Volver"; setOnClickListener { finish() }
                })
                addView(TextView(context).apply { text = nombre; textSize = 24f; setTextColor(tema.texto); typeface = tema.titulo })
            })
            if (docs.size > 8) addView(buscar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(tema.fondo)
            addView(arriba)
            addView(ScrollView(context).apply { addView(lista) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        pintar("")
    }

    private fun bonito(n: String) = n.substringBeforeLast('.')
        .replace(Regex("^\\d{4}-\\d{2}-\\d{2}_"), "").replace('_', ' ').replace('-', ' ')
        .replaceFirstChar { it.uppercase() }

    private fun fecha(n: String) = Regex("^(\\d{4})-(\\d{2})-(\\d{2})_").find(n)?.let { "${it.groupValues[3]}/${it.groupValues[2]}/${it.groupValues[1]}" }

    private fun pintar(filtro: String) {
        lista.removeAllViews()
        val f = filtro.trim().lowercase()
        val visibles = docs.filter { f.isEmpty() || it.ruta.lowercase().contains(f) }
        if (visibles.isEmpty()) lista.addView(TextView(this).apply {
            text = "Nada por aquí."; textSize = 14f; setTextColor(tema.suave); setPadding(0, dp(20), 0, 0)
        })
        visibles.forEach { d ->
            lista.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = tema.caja(context, tema.tarjeta, 16, tema.borde)
                setPadding(dp(16), dp(12), dp(16), dp(12))
                isClickable = true; isFocusable = true
                setOnClickListener { DocumentoActivity.abrir(this@CarpetaActivity, d) }
                addView(TextView(context).apply { text = bonito(d.nombre); textSize = 15.5f; setTextColor(tema.texto) })
                val detalle = listOfNotNull(fecha(d.nombre), d.ruta.substringBeforeLast('/', "").ifEmpty { null },
                    d.nombre.substringAfterLast('.', "").uppercase().ifEmpty { null }).joinToString(" · ")
                addView(TextView(context).apply { text = detalle; textSize = 12f; setTextColor(tema.suave); setPadding(0, dp(3), 0, 0); maxLines = 1 })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
    }
}
