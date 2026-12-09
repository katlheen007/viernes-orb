package com.viernes.esfera

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * Ajustes: estilo de la app, dirección del Mac, contraseña y color de la esfera.
 * Desde el Mac se pueden rellenar solos con:
 *   adb shell am start -n com.viernes.esfera/.AjustesActivity --es url "http://..." --es token "..." [--es clave "sk-ant-..."] [--es github "github_pat_..."]
 */
private val LIMITACIONES = """
• En modo básico (sin IA) solo hace cosas del móvil: hora, alarmas, temporizadores, linterna, abrir apps, música en YouTube y calendario.
• Con tu ordenador: tiene que estar encendido, con el asistente abierto y Tailscale activado en los dos.
• Con tu Claude Pro por la nube: tarda 1 o 2 minutos y hay un límite de veces al día según tu plan de Claude.
• Con la API de Claude: contesta al momento, pero se paga aparte por uso.
• Con Gemini gratis: contesta al momento, con un límite diario; Google puede usar esas conversaciones para mejorar sus productos.
• El oído («Oye …») solo funciona con su botón de ajustes rápidos encendido (gasta algo de batería).
• Con el móvil bloqueado te pide huella o PIN antes de escucharte.
• No ve nada de tu móvil: fotos, contactos, WhatsApp ni llamadas (los vídeos, solo si se los compartes).
""".trim()

private val ACCESOS = """
En el móvil
• Micrófono: con la esfera abierta y, si lo enciendes, para oír «Oye …» (dentro del móvil, sin enviar audio).
• Notificaciones e internet.
• Abrir apps, hora y fecha, linterna, alarmas y temporizadores.
• Calendario del móvil: leer («¿qué tengo hoy?») y apuntar («apúntame el dentista el martes a las 5»).
• Su propio color y estilo («ponte rosa», «estilo Lino»).

En tu ordenador (si lo conectas)
• La carpeta de tu asistente: lee todo; escribe notas, pendientes, guiones y documentos.
• Internet: buscar noticias, precios, horarios…
• Recibir los vídeos que le compartas desde la galería.
""".trim()

class AjustesActivity : Activity() {
    private var estadoVozRefrescar: (() -> Unit)? = null
    private var calendarioRefrescar: (() -> Unit)? = null
    private var interruptorVoz: android.widget.Switch? = null
    override fun onResume() {
        super.onResume(); estadoVozRefrescar?.invoke(); calendarioRefrescar?.invoke() // al volver de dar un permiso
        // si «Oye Viernes» estaba encendido pero Android paró el servicio (p. ej. al actualizar la app), revivirlo
        if (Escucha.activa(this)) try { Escucha.encender(this) } catch (e: Exception) { }
        interruptorVoz?.let { if (it.isChecked != Escucha.activa(this)) it.isChecked = Escucha.activa(this) }
    }
    /** Si la escucha está encendida, la reinicia para que use el ajuste nuevo. */
    private fun reiniciarEscucha() { if (Escucha.activa(this)) { Escucha.apagar(this); Escucha.encender(this) } }
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra("clave")?.let { Config.guardarClaveClaude(this, it) }
        intent.getStringExtra("github")?.let { Config.guardarGithub(this, it) }
        intent.getStringExtra("url")?.let { u -> Config.guardar(this, u, intent.getStringExtra("token") ?: Config.token(this)) }
        val tema = Tema.actual(this)
        tema.barras(this); tema.teclado(this)

        fun etiqueta(t: String, arriba: Int = 0) = TextView(this).apply {
            text = t; textSize = 13f; setTextColor(tema.suave)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(arriba), 0, dp(6))
        }

        val titulo = TextView(this).apply {
            text = "${Config.N}"; textSize = if (tema.serifa) 38f else 32f; setTextColor(tema.texto)
            typeface = tema.titulo; setPadding(0, 0, 0, dp(18))
        }

        // --- Estilo de la app: 4 opciones; al elegir una se guarda y la pantalla se repinta ---
        val estilos = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            Tema.TODOS.forEachIndexed { i, t ->
                val elegido = t.clave == tema.clave
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    setPadding(dp(4), dp(10), dp(4), dp(10))
                    background = tema.caja(context, if (elegido) tema.botonFondo else tema.tarjeta, 16, if (elegido) null else tema.borde)
                    isClickable = true; isFocusable = true
                    contentDescription = "Estilo ${t.nombre}" + if (elegido) ", elegido" else ""
                    // muestra: el fondo del estilo con un puntito de su texto
                    addView(View(context).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL; setColor(t.fondo); setStroke(dp(2), t.texto)
                        }
                    }, LinearLayout.LayoutParams(dp(26), dp(26)))
                    addView(TextView(context).apply {
                        text = t.nombre; textSize = 13f; gravity = Gravity.CENTER
                        setTextColor(if (elegido) tema.botonTexto else tema.texto)
                        setPadding(0, dp(6), 0, 0)
                    })
                    setOnClickListener {
                        if (!elegido) { Tema.guardar(this@AjustesActivity, t.clave); recreate() }
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i > 0) marginStart = dp(8)
                })
            }
        }

        // --- Conexión con el Mac ---
        val estado = TextView(this).apply { textSize = 14f; setPadding(0, dp(12), 0, 0) }
        val url = EditText(this).apply {
            hint = "http://100.x.x.x:8765"; setText(Config.url(this@AjustesActivity))
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            tema.estilizar(this)
        }
        val token = EditText(this).apply {
            hint = "Contraseña del servidor"; setText(Config.token(this@AjustesActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            tema.estilizar(this)
        }
        val claveClaude = EditText(this).apply {
            hint = "sk-ant-… (opcional)"; setText(Config.claveClaude(this@AjustesActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            tema.estilizar(this)
        }
        val claveGemini = EditText(this).apply {
            hint = "AIza… (opcional, gratis)"; setText(Config.claveGemini(this@AjustesActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            tema.estilizar(this)
        }
        val github = EditText(this).apply {
            hint = "github_pat_… (solo de tu repositorio)"; setText(Config.github(this@AjustesActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            tema.estilizar(this)
        }
        val estadoGithub = TextView(this).apply { textSize = 14f; setPadding(0, dp(6), 0, 0) }
        val probar = Button(this).apply {
            text = "Guardar y probar"
            tema.estilizar(this, principal = true)
            setOnClickListener {
                Config.guardar(this@AjustesActivity, url.text.toString(), token.text.toString())
                Config.guardarClaveClaude(this@AjustesActivity, claveClaude.text.toString())
                Config.guardarClaveGemini(this@AjustesActivity, claveGemini.text.toString())
                Config.guardarGithub(this@AjustesActivity, github.text.toString())
                if (url.text.isNotBlank()) Config.guardarModo(this@AjustesActivity, "ordenador")
                estado.setTextColor(tema.suave)
                estado.text = "Buscando tu ordenador…"
                estadoGithub.text = ""
                thread {
                    val ok = Mac.probar(applicationContext)
                    val gh = if (Github.listo(applicationContext)) Github.probar(applicationContext) else null
                    runOnUiThread {
                        if (gh != null) {
                            estadoGithub.setTextColor(if (gh) tema.ok else tema.error)
                            estadoGithub.text = if (gh) "● Conectada con GitHub: ${Config.N} en la nube lista" else "● GitHub no acepta el token. ¿Lo copiaste entero y tiene acceso a tu repositorio?"
                        }
                        estado.setTextColor(if (ok) tema.ok else tema.error)
                        estado.text = if (ok) "● Conectada con tu ordenador" else "● No encuentro tu ordenador. ¿Está encendido y con Tailscale activo?"
                    }
                }
            }
        }
        val avanzado = LinearLayout(this)
        val verAvanzado = Button(this).apply {
            text = "Ajustes avanzados ▾"; tema.estilizar(this, principal = false)
            setOnClickListener { avanzado.visibility = if (avanzado.visibility == View.GONE) View.VISIBLE else View.GONE
                text = if (avanzado.visibility == View.GONE) "Ajustes avanzados ▾" else "Ajustes avanzados ▴" }
        }
        val conexion = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (tema.conTarjeta) {
                background = tema.caja(context, tema.tarjeta, 22, tema.borde)
                setPadding(dp(18), dp(16), dp(18), dp(18))
            }
            addView(Button(context).apply {
                text = "📷  Conectar con mi ordenador"; tema.estilizar(this, principal = true)
                setOnClickListener { startActivity(Intent(this@AjustesActivity, BienvenidaActivity::class.java).putExtra("paso", "conectar")) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(TextView(context).apply {
                text = if (Config.modo(this@AjustesActivity) == "ordenador" && Config.listo(this@AjustesActivity)) "Conectada a un ordenador. Escanea otra vez si cambias de ordenador."
                    else if (Config.modo(this@AjustesActivity) == "ia") "Ahora: solo móvil con IA. Escanea el código de tu ordenador si quieres que piense con él."
                    else "Ahora: modo básico (sin IA). Escanea el código de tu ordenador o elige otra opción abajo."
                textSize = 14f; setTextColor(tema.suave); setPadding(0, dp(8), 0, dp(4))
            })
            addView(Button(context).apply {
                text = "✨  Otras formas de conectarme"; tema.estilizar(this, principal = false)
                setOnClickListener { startActivity(Intent(this@AjustesActivity, BienvenidaActivity::class.java).putExtra("paso", "elegir")) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            addView(verAvanzado, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            addView(avanzado)
        }
        avanzado.apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            addView(etiqueta("Dirección de tu ordenador"))
            addView(url)
            addView(etiqueta("Contraseña", 14))
            addView(token)
            addView(etiqueta("Token de GitHub: ${Config.N} en la nube y «Tus cosas» sin el ordenador", 14))
            addView(github)
            addView(etiqueta("Clave de la API de Claude (opcional, de pago)", 14))
            addView(claveClaude)
            addView(etiqueta("Clave de Gemini (gratis, de Google AI Studio)", 14))
            addView(claveGemini)
            addView(probar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
            addView(estado)
            addView(estadoGithub)
        }

        // --- Color de la esfera: 10 círculos en filas de 5 ---
        val circulos = mutableListOf<Pair<String, View>>()
        fun pintarCirculos() {
            val elegido = Config.color(this)
            for ((clave, v) in circulos) {
                val color = Config.COLORES.first { it.first == clave }.third
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(color)
                    if (clave == elegido) setStroke(dp(3), tema.texto) else setStroke(dp(1), tema.borde)
                }
            }
        }
        val colores = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (tema.conTarjeta) {
                background = tema.caja(context, tema.tarjeta, 22, tema.borde)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            Config.COLORES.chunked(5).forEachIndexed { f, fila ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    fila.forEach { (clave, nombre, _) ->
                        addView(LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                            val circulo = View(context).apply {
                                contentDescription = "Esfera $nombre"
                                isClickable = true; isFocusable = true
                                setOnClickListener {
                                    Config.guardarColor(this@AjustesActivity, clave)
                                    EsferaWidget.refrescar(this@AjustesActivity)
                                    pintarCirculos()
                                }
                            }
                            circulos += clave to circulo
                            addView(circulo, LinearLayout.LayoutParams(dp(44), dp(44)))
                            addView(TextView(context).apply {
                                text = nombre; textSize = 11f; setTextColor(tema.suave); gravity = Gravity.CENTER
                                setPadding(0, dp(4), 0, 0); maxLines = 1
                            })
                        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (f > 0) topMargin = dp(12)
                })
            }
        }
        pintarCirculos()

        // --- «Oye Viernes»: frase corta y permisos para abrirse sola ---
        val estadoVoz = TextView(this).apply { textSize = 13f; setTextColor(tema.suave); setLineSpacing(0f, 1.2f); setPadding(0, dp(10), 0, 0) }
        fun pintarEstadoVoz() {
            val faltan = mutableListOf<String>()
            estadoVoz.text = (if (faltan.isEmpty()) "Todo listo. Enciéndela aquí arriba o con el botón «Oye ${Config.N}» de los ajustes rápidos."
                else "Falta: " + faltan.joinToString(", ") + ".") +
                "\nFunciona sin internet: tu voz se detecta dentro del móvil y no se envía a ningún sitio. Gasta algo de batería: apágala cuando no la uses."
        }
        val encendida = android.widget.Switch(this).apply {
            text = "Escuchar «Oye ${Config.N}»"; setTextColor(tema.texto); textSize = 16f
            isChecked = Escucha.activa(this@AjustesActivity)
            setOnCheckedChangeListener { _, v ->
                if (v) {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
                    Escucha.encender(this@AjustesActivity)
                } else Escucha.apagar(this@AjustesActivity)
                android.service.quicksettings.TileService.requestListeningState(this@AjustesActivity,
                    ComponentName(this@AjustesActivity, TileOyeViernes::class.java))
            }
        }
        interruptorVoz = encendida
        val soloViernes = android.widget.Switch(this).apply {
            text = "Responder también a «${Config.N}» a secas"; setTextColor(tema.texto); textSize = 14f
            isChecked = Escucha.soloViernes(this@AjustesActivity)
            setPadding(0, dp(12), 0, 0)
            setOnCheckedChangeListener { _, v -> Escucha.guardarSoloViernes(this@AjustesActivity, v); reiniciarEscucha() }
        }
        val permisosVoz = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(context).apply {
                text = "Que no se apague"; tema.estilizar(this, principal = false)
                setOnClickListener {
                    @android.annotation.SuppressLint("BatteryLife")
                    val i = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:$packageName"))
                    startActivity(i)
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        pintarEstadoVoz()
        estadoVozRefrescar = { pintarEstadoVoz() }
        val oye = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (tema.conTarjeta) {
                background = tema.caja(context, tema.tarjeta, 22, tema.borde)
                setPadding(dp(18), dp(16), dp(18), dp(18))
            }
            addView(encendida)
            addView(soloViernes)
            addView(permisosVoz, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            addView(estadoVoz)
        }

        // --- Sobre Viernes: dos botones que despliegan una lista corta ---
        val infoTexto = TextView(this).apply {
            textSize = 14f; setTextColor(tema.texto); setLineSpacing(0f, 1.3f); visibility = View.GONE
            background = tema.caja(context, tema.tarjeta, 18, tema.borde)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        var abierto = ""
        fun mostrar(cual: String, contenido: String) {
            if (abierto == cual) { infoTexto.visibility = View.GONE; abierto = ""; return }
            abierto = cual; infoTexto.text = contenido; infoTexto.visibility = View.VISIBLE
        }
        val botonesInfo = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(context).apply {
                text = "Limitaciones"; tema.estilizar(this, principal = false)
                setOnClickListener { mostrar("lim", LIMITACIONES) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(context).apply {
                text = "A qué tengo acceso"; tema.estilizar(this, principal = false)
                setOnClickListener { mostrar("acc", ACCESOS) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
        }

        val haywidget = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, EsferaWidget::class.java)).isNotEmpty()
        val ayuda = TextView(this).apply {
            textSize = 14f; setTextColor(tema.suave); setLineSpacing(0f, 1.2f)
            text = (if (haywidget) "La esfera ya está en tu pantalla de inicio. " else
                "Para poner la esfera: mantén pulsado un hueco de la pantalla de inicio → Widgets → ${Config.N}. ") +
                "Tócala y habla. Toca la esfera otra vez para responder o para que se calle; toca fuera para cerrar.\n\n" +
                "Para mandar un vídeo a tu ordenador: en la galería, Compartir → ${Config.N} (a mi ordenador). Luego dile a la esfera qué hacer, " +
                "por ejemplo: «quítale los silencios y mándalo a CapCut». Te llegará una notificación cuando esté listo."
            setPadding(0, dp(28), 0, 0)
        }

        // --- Calendario donde apunta Viernes ---
        val calendarioBoton = Button(this).apply {
            tema.estilizar(this, principal = false)
            fun pintar() {
                text = if (!Calendario.permisoEscribir(context)) "Dar permiso al calendario"
                else Calendario.escribibles(context).firstOrNull { it.first == Calendario.elegido(context) }?.second ?: "Sin calendarios"
            }
            pintar()
            setOnClickListener {
                if (!Calendario.permisoEscribir(context)) {
                    requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 33)
                    return@setOnClickListener
                }
                val lista = Calendario.escribibles(context)
                android.app.AlertDialog.Builder(this@AjustesActivity)
                    .setTitle("¿Dónde apunto tus cosas?")
                    .setItems(lista.map { it.second }.toTypedArray()) { _, i -> Calendario.elegir(context, lista[i].first); pintar() }
                    .show()
            }
            calendarioRefrescar = { pintar() }
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(48), dp(24), dp(32))
            addView(titulo)
            addView(etiqueta("Estilo de la app"))
            addView(estilos)
            addView(etiqueta("Conexión", 24))
            addView(conexion)
            addView(etiqueta("Color de la esfera", 24))
            addView(colores)
            addView(etiqueta("Oye ${Config.N}", 24))
            addView(oye)
            addView(etiqueta("Calendario donde apunto", 24))
            addView(calendarioBoton)
            addView(etiqueta("Sobre ${Config.N}", 24))
            addView(botonesInfo)
            addView(infoTexto, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            addView(ayuda)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(tema.fondo); addView(col) })

        val faltan = listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty()) requestPermissions(faltan.toTypedArray(), 1)
        EsferaWidget.refrescar(this)
        if (Config.listo(this) || Github.listo(this)) probar.performClick()
    }
}
