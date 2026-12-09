package com.viernes.esfera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlin.concurrent.thread

/**
 * Primeros pasos para alguien que acaba de instalar la app:
 * hola → ¿cómo me conectas? → (Tailscale → escanear QR del ordenador) o (nombre) → permisos → ¡listo!
 * Pensada para que nadie tenga que escribir direcciones ni contraseñas.
 */
class BienvenidaActivity : Activity() {
    private lateinit var tema: Tema
    private lateinit var col: LinearLayout
    private var pasoActual: () -> Unit = {}

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tema = Tema.actual(this); tema.barras(this); tema.teclado(this)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(26), dp(40), dp(26), dp(32)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(tema.fondo); isFillViewport = true; addView(col) })
        when (intent.getStringExtra("paso")) { "conectar" -> tailscale(); "elegir" -> conexion(); else -> hola() }
    }

    // Al volver de Play Store, de Tailscale o de un permiso, repinta el paso (por si algo cambió).
    override fun onResume() { super.onResume(); pasoActual() }

    // ---------- piezas de pantalla ----------

    private fun pantalla(paso: () -> Unit, orbe: Boolean = false) {
        pasoActual = paso
        col.removeAllViews()
        if (orbe) col.addView(OrbeView(this).apply { paleta = Config.color(this@BienvenidaActivity); claro = tema.claro },
            LinearLayout.LayoutParams(dp(170), dp(170)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(18) })
    }

    private fun titulo(t: String) = col.addView(TextView(this).apply {
        text = t; textSize = if (tema.serifa) 30f else 26f; setTextColor(tema.texto); typeface = tema.titulo
        setPadding(0, 0, 0, dp(10))
    })

    private fun texto(t: String, suave: Boolean = false) = col.addView(TextView(this).apply {
        text = t; textSize = if (suave) 14f else 16f; setTextColor(if (suave) tema.suave else tema.texto)
        setLineSpacing(0f, 1.25f); setPadding(0, 0, 0, dp(12))
    })

    private fun boton(t: String, principal: Boolean = true, accion: () -> Unit): Button = Button(this).apply {
        text = t; tema.estilizar(this, principal); setOnClickListener { accion() }
    }.also { col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }) }

    /** Tarjeta grande que se pulsa (para elegir una opción). */
    private fun opcion(icono: String, t: String, sub: String, accion: () -> Unit) = col.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(16))
        background = tema.caja(context, tema.tarjeta, bordeColor = tema.borde)
        addView(TextView(context).apply { text = "$icono  $t"; textSize = 17f; setTextColor(tema.texto); typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) })
        addView(TextView(context).apply { text = sub; textSize = 14f; setTextColor(tema.suave); setPadding(0, dp(6), 0, 0); setLineSpacing(0f, 1.2f) })
        isClickable = true; setOnClickListener { accion() }
    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

    private fun hueco() = col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

    // ---------- pasos ----------

    private fun hola() { pantalla(::hola, orbe = true)
        titulo("Hola 👋")
        texto("Soy tu nueva asistente. Me hablas con la voz, te contesto, te apunto cosas y, si me conectas a tu ordenador, también trabajo con tus archivos.")
        texto("Vamos a dejarme lista en un par de minutos.", suave = true)
        hueco()
        boton("Empezar") { conexion() }
    }

    private fun conexion() { pantalla(::conexion)
        titulo("¿Cómo me conectas?")
        texto("Elige la que mejor te venga. Puedes cambiarlo cuando quieras en Ajustes.", suave = true)
        opcion("💻", "Con mi ordenador · recomendado",
            "Pienso con la IA de tu ordenador (Claude o Gemini). Escribo guiones, leo tus documentos, te apunto en el calendario y edito tus vídeos en CapCut.") { tailscale() }
        opcion("✨", "Solo en el móvil, con IA",
            "Sin ordenador. Charlo contigo, te ayudo con ideas y textos, y hago todo lo del móvil. Con Gemini (gratis, con tu cuenta de Google) o con Claude.") { ia() }
        opcion("📱", "Solo en el móvil, básico",
            "Sin IA y sin cuentas: hora, alarmas, linterna, música, el tiempo, cuentas, abrir apps y más.") { nombre("movil") }
    }

    // ---------- solo móvil con IA ----------

    private fun ia() { pantalla(::ia)
        titulo("¿Con qué IA pienso?")
        texto("Elige mi cerebro para cuando no tengas el ordenador. Puedes cambiarlo cuando quieras en Ajustes.", suave = true)
        opcion("✨", "Con Gemini, gratis",
            "Solo necesitas tu cuenta de Google. Te contesto al momento. El plan gratis tiene un límite diario y Google puede usar las conversaciones para mejorar sus productos.") { iaGemini() }
        opcion("☁️", "Con mi Claude Pro o Max",
            "Usa tu suscripción, sin pagar nada más. Tus mensajes van a tu GitHub y Claude te contesta desde la nube en 1 o 2 minutos (te aviso con una notificación).") { iaPro() }
        opcion("⚡", "Con una clave de la API de Claude",
            "Te contesto al momento. Ojo: la API se paga aparte por uso, no va incluida en Claude Pro.") { iaApi() }
        boton("Atrás", principal = false) { conexion() }
    }

    private fun campo(pista: String, valor: String, secreto: Boolean = false) = EditText(this).apply {
        hint = pista; setText(valor); setSingleLine(); tema.estilizar(this)
        if (secreto) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
    }.also { col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }) }

    private fun web(url: String) = try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}

    private fun aviso(t: String, ok: Boolean = false) = col.addView(TextView(this).apply {
        text = t; textSize = 14f; setTextColor(if (ok) tema.ok else tema.error); setPadding(0, dp(4), 0, dp(8)); setLineSpacing(0f, 1.2f)
    })

    /** Tarjeta de un paso numerado: número, título, explicación y (si hace falta) su botón. Devuelve la tarjeta. */
    private fun paso(n: Int, t: String, explica: String, boton: String? = null, accion: (() -> Unit)? = null): LinearLayout {
        val tarjeta = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(16))
            background = tema.caja(context, tema.tarjeta, bordeColor = tema.borde)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(TextView(context).apply {
                    text = "$n"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(tema.botonTexto)
                    background = tema.caja(context, tema.botonFondo, 999)
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })
                addView(TextView(context).apply { text = t; textSize = 17f; setTextColor(tema.texto)
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) })
            })
            addView(TextView(context).apply { text = explica; textSize = 14f; setTextColor(tema.suave); setLineSpacing(0f, 1.2f); setPadding(0, dp(8), 0, 0) })
            if (boton != null && accion != null) addView(Button(context).apply {
                text = boton; tema.estilizar(this, principal = false); setOnClickListener { accion() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        }
        col.addView(tarjeta, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        return tarjeta
    }

    private fun iaPro(error: String? = null) { pantalla({ iaPro(error) })
        titulo("Con tu Claude Pro")
        texto("Claude no deja usar la suscripción dentro de otras apps, así que lo hacemos por la vía oficial: tu asistente vive en tu GitHub y Claude le contesta desde la nube. Son 3 pasos y solo se hacen una vez.", suave = true)
        paso(1, "Crea tu asistente", "Se crea una copia privada en tu cuenta de GitHub (gratis). Ponle el nombre que quieras.",
            "Crear en GitHub ↗") { web(PLANTILLA) }
        paso(2, "Actívalo en Claude", "En Claude Code (con tu cuenta Pro o Max) creas una «rutina» que conteste a tu asistente. Te lo explicamos paso a paso con capturas.",
            "Ver cómo se activa ↗") { web(GUIA_NUBE) }
        val p3 = paso(3, "Conéctalo con esta app", "Escribe tu repositorio y pega una llave de acceso (solo para ese repositorio, con permiso de «Contents: lectura y escritura»).")
        val repo = EditText(this).apply { hint = "tu-usuario/tu-asistente"; setText(Config.repo(this@BienvenidaActivity)); setSingleLine(); tema.estilizar(this) }
        val llave = EditText(this).apply { hint = "github_pat_…"; setText(Config.github(this@BienvenidaActivity)); setSingleLine(); tema.estilizar(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val ancho = { m: Int -> LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(m) } }
        p3.addView(repo, ancho(12)); p3.addView(llave, ancho(8))
        p3.addView(Button(this).apply { text = "Crear la llave en GitHub ↗"; tema.estilizar(this, principal = false)
            setOnClickListener { web("https://github.com/settings/personal-access-tokens/new") } }, ancho(10))
        error?.let { aviso(it) }
        hueco()
        boton("Probar y seguir") {
            Config.guardarRepo(this, repo.text.toString().removePrefix("https://github.com/")); Config.guardarGithub(this, llave.text.toString())
            val app = applicationContext
            thread {
                val ok = Github.listo(app) && Github.probar(app)
                runOnUiThread {
                    if (ok) { Config.guardarModo(this, "ia"); nombre("ia") }
                    else iaPro("No consigo entrar en ese repositorio. Revisa que sea usuario/repositorio y que la llave tenga permiso de lectura y escritura en él.")
                }
            }
        }
        boton("Atrás", principal = false) { ia() }
    }

    private fun iaGemini(error: String? = null) { pantalla({ iaGemini(error) })
        titulo("Con Gemini, gratis")
        texto("Son 2 pasos y solo se hacen una vez.", suave = true)
        paso(1, "Consigue tu clave", "Entra con tu cuenta de Google en Google AI Studio y pulsa «Create API key». Es gratis y no pide tarjeta.",
            "Abrir Google AI Studio ↗") { web("https://aistudio.google.com/apikey") }
        val p2 = paso(2, "Pégala aquí", "Cópiala entera (empieza por «AIza…»). Se guarda solo en este móvil.")
        val clave = EditText(this).apply { hint = "AIza…"; setText(Config.claveGemini(this@BienvenidaActivity)); setSingleLine(); tema.estilizar(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        p2.addView(clave, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        error?.let { aviso(it) }
        hueco()
        boton("Probar y seguir") {
            Config.guardarClaveGemini(this, clave.text.toString())
            val app = applicationContext
            thread {
                val r = if (Gemini.lista(app)) Gemini.preguntar(app, "Saluda en tres palabras.") else Mac.Resultado.Error("Pega tu clave primero.")
                runOnUiThread {
                    if (r is Mac.Resultado.Ok) { Gemini.olvidar(); Config.guardarModo(this, "ia"); nombre("ia") }
                    else iaGemini((r as Mac.Resultado.Error).texto.takeIf { it != Mac.DORMIDA } ?: "Pega tu clave primero.")
                }
            }
        }
        boton("Atrás", principal = false) { ia() }
    }

    private fun iaApi(error: String? = null) { pantalla({ iaApi(error) })
        titulo("Con una clave de la API")
        texto("Consigue tu clave en la consola de Claude (necesitas añadir saldo: se cobra por uso, aparte de cualquier suscripción) y pégala aquí.")
        boton("Conseguir mi clave", principal = false) { web("https://console.anthropic.com/settings/keys") }
        val clave = campo("sk-ant-…", Config.claveClaude(this), secreto = true)
        error?.let { aviso(it) }
        texto("Tu clave se guarda solo en este móvil.", suave = true)
        hueco()
        boton("Probar y seguir") {
            Config.guardarClaveClaude(this, clave.text.toString())
            val app = applicationContext
            thread {
                val r = if (Nube.lista(app)) Nube.preguntar(app, "Saluda en tres palabras.") else Mac.Resultado.Error("")
                runOnUiThread {
                    if (r is Mac.Resultado.Ok) { Nube.olvidar(); Config.guardarModo(this, "ia"); nombre("ia") }
                    else iaApi("Claude no acepta esa clave (o la cuenta no tiene saldo). Cópiala entera y revisa tu saldo en la consola.")
                }
            }
        }
        boton("Atrás", principal = false) { ia() }
    }

    private fun tailscaleInstalado() = try { packageManager.getPackageInfo(TAILSCALE, 0); true } catch (_: PackageManager.NameNotFoundException) { false }

    private fun tailscale() { pantalla(::tailscale)
        titulo("Un túnel privado")
        if (!tailscaleInstalado()) {
            texto("Para hablar con tu ordenador desde cualquier sitio (en casa o en la calle) uso Tailscale: una red privada y gratis entre tus aparatos. Nadie más puede entrar.")
            texto("1. Instala Tailscale.\n2. Ábrela y entra con la MISMA cuenta que usaste en tu ordenador.\n3. Déjala activada.", suave = false)
            boton("Instalar Tailscale") { abrirTienda() }
            boton("Ya la tengo, seguir", principal = false) { if (tailscaleInstalado()) escanear() else tailscale() }
        } else {
            texto("✓ Tailscale está instalada.")
            texto("Comprueba que está activada y con la misma cuenta que en tu ordenador.", suave = true)
            boton("Seguir") { escanear() }
            boton("Abrir Tailscale", principal = false) { packageManager.getLaunchIntentForPackage(TAILSCALE)?.let { startActivity(it) } }
        }
    }

    private fun abrirTienda() = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$TAILSCALE")))
    } catch (_: Exception) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$TAILSCALE")))
    }

    private fun escanear(error: String? = null) { pantalla({ escanear(error) })
        titulo("Escanea el código")
        texto("En tu ordenador, abre la terminal en la carpeta de tu asistente y escribe:")
        col.addView(TextView(this).apply {
            text = "./conectar-movil.sh"; textSize = 16f; setTextColor(tema.texto); typeface = android.graphics.Typeface.MONOSPACE
            background = tema.caja(context, tema.tarjeta, 12, tema.borde); setPadding(dp(14), dp(10), dp(14), dp(10))
        })
        texto("\nAparecerá un código QR en la pantalla. Apúntalo con la cámara y listo: no tienes que escribir nada.", suave = true)
        error?.let { e -> col.addView(TextView(this).apply { text = e; textSize = 14f; setTextColor(tema.error); setPadding(0, dp(4), 0, dp(8)); setLineSpacing(0f, 1.2f) }) }
        hueco()
        boton("📷  Escanear código") { lanzarEscaner() }
        boton("Atrás", principal = false) { conexion() }
    }

    private fun lanzarEscaner() {
        val opciones = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(this, opciones).startScan()
            .addOnSuccessListener { b ->
                val n = Config.aplicarQR(this, b.rawValue ?: "")
                if (n == null) escanear("Ese código no es de tu asistente. Escanea el que aparece al ejecutar conectar-movil.sh.")
                else probar(n)
            }
            .addOnFailureListener { escanear("No pude abrir el lector de códigos. Comprueba que Google Play está actualizado e inténtalo otra vez.") }
    }

    private fun probar(nombre: String) {
        pantalla({}, orbe = true)
        titulo("Conectando…"); texto("Buscando tu ordenador.", suave = true)
        val app = applicationContext
        thread {
            val ok = Mac.probar(app)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (ok) conectada(nombre)
                else escanear("Leí el código, pero no encuentro tu ordenador. Revisa que:\n• el ordenador está encendido y el asistente abierto,\n• Tailscale está activada en los dos, con la misma cuenta.")
            }
        }
    }

    private fun conectada(nombre: String) { pantalla({ conectada(nombre) }, orbe = true)
        titulo("¡Hola! Soy $nombre")
        texto("Ya estamos conectadas con tu ordenador. ✓")
        hueco()
        boton("Seguir") { tu() }
    }

    private fun nombre(modo: String) { pantalla({ nombre(modo) }, orbe = true)
        titulo("¿Cómo me llamo?")
        texto("Ponme el nombre que quieras: es como me vas a llamar («Oye …»).", suave = true)
        val campo = EditText(this).apply { hint = "Viernes"; setText(Config.nombre(this@BienvenidaActivity).takeIf { it != "Viernes" } ?: ""); tema.estilizar(this); setSingleLine() }
        col.addView(campo)
        hueco()
        boton("Seguir") { Config.guardarNombre(this, campo.text.toString()); Config.guardarModo(this, modo); tu() }
        boton("Atrás", principal = false) { conexion() }
    }

    private fun tu() { pantalla(::tu, orbe = true)
        titulo("¿Y tú cómo te llamas?")
        texto("Para saludarte por tu nombre. Solo se guarda en este móvil.", suave = true)
        val campo = EditText(this).apply { hint = "Tu nombre"; setText(Config.usuario(this@BienvenidaActivity)); tema.estilizar(this); setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS }
        col.addView(campo)
        hueco()
        boton("Seguir") { Config.guardarUsuario(this, campo.text.toString()); permisos() }
        boton("Prefiero no decirlo", principal = false) { permisos() }
    }

    private fun tiene(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun permisos() { pantalla(::permisos)
        titulo("Permisos")
        texto("Te los pido uno a uno y te digo para qué. Puedes decir que no a los opcionales.", suave = true)
        permiso("🎙", "Micrófono", "Para oírte cuando me hablas.", arrayOf(Manifest.permission.RECORD_AUDIO))
        if (Build.VERSION.SDK_INT >= 33)
            permiso("🔔", "Notificaciones", "Para avisarte cuando termino algo (por ejemplo, un vídeo en CapCut).", arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        permiso("📅", "Calendario (opcional)", "Para decirte qué tienes hoy y apuntarte citas.", arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        hueco()
        boton(if (tiene(Manifest.permission.RECORD_AUDIO)) "Seguir" else "Seguir sin micrófono") { listo() }
    }

    private fun permiso(icono: String, t: String, para: String, p: Array<String>) {
        val dado = p.all { tiene(it) }
        opcion(icono, if (dado) "$t  ✓" else t, if (dado) "Listo." else "$para\nToca para darlo.") {
            if (!dado) requestPermissions(p, 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        pasoActual()
    }

    private fun listo() { pantalla(::listo, orbe = true)
        Config.guardarBienvenida(this, true)
        titulo("¡Todo listo!")
        texto("Toca la esfera y dime «hola ${Config.nombre(this)}».")
        val mgr = getSystemService(android.appwidget.AppWidgetManager::class.java)
        if (mgr.isRequestPinAppWidgetSupported) {
            texto("¿Me pongo en tu pantalla de inicio? Así me llamas con un toque.", suave = true)
            boton("✨  Poner la esfera en mi pantalla", principal = false) {
                mgr.requestPinAppWidget(android.content.ComponentName(this, EsferaWidget::class.java), null, null)
            }
        }
        hueco()
        boton("🎙  Hablar con ${Config.nombre(this)}") {
            startActivity(Intent(this, InicioActivity::class.java)); startActivity(Intent(this, HablarActivity::class.java)); finish()
        }
        boton("Ir al inicio", principal = false) { startActivity(Intent(this, InicioActivity::class.java)); finish() }
    }

    companion object {
        const val TAILSCALE = "com.tailscale.ipn"
        // Enlaces del proyecto público (se cambian aquí cuando exista el repositorio)
        const val PLANTILLA = "https://github.com/katlheen007/viernes-orb/generate"
        const val GUIA_NUBE = "https://github.com/katlheen007/viernes-orb/blob/main/docs/NUBE.md"
    }
}
