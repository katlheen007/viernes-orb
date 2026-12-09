package com.viernes.esfera

import android.content.Context

/** Dirección del Mac y contraseña, guardadas solo en este móvil. */
object Config {
    private const val PREFS = "viernes"
    fun url(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("url", "") ?: ""
    fun token(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("token", "") ?: ""
    fun guardar(c: Context, url: String, token: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("url", url.trim().trimEnd('/'))
            .putString("token", token.trim())
            .apply()
    }
    /** Colores de la esfera: clave → (nombre en pantalla, color base en reposo). */
    val COLORES: List<Triple<String, String, Int>> = listOf(
        Triple("verde", "Verde", android.graphics.Color.rgb(125, 214, 160)),
        Triple("verde_claro", "Verde claro", android.graphics.Color.rgb(175, 238, 135)),
        Triple("blanco", "Blanco", android.graphics.Color.rgb(235, 235, 245)),
        Triple("indigo", "Índigo", android.graphics.Color.rgb(56, 56, 153)),
        Triple("celeste", "Celeste", android.graphics.Color.rgb(110, 200, 245)),
        Triple("rosa", "Rosa", android.graphics.Color.rgb(245, 130, 185)),
        Triple("rojo", "Rojo", android.graphics.Color.rgb(230, 65, 65)),
        Triple("naranja", "Naranja", android.graphics.Color.rgb(248, 145, 50)),
        Triple("amarillo", "Amarillo", android.graphics.Color.rgb(245, 205, 70)),
        Triple("cafe", "Café", android.graphics.Color.rgb(170, 115, 72)),
    )

    /** Color elegido para la esfera (una de las claves de COLORES). */
    fun color(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("color", "blanco") ?: "blanco"
    fun guardarColor(c: Context, color: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("color", color).apply()
    }
    fun dibujo(color: String) = when (color) {
        "blanco" -> R.drawable.esfera_blanco
        "indigo" -> R.drawable.esfera_indigo
        "verde_claro" -> R.drawable.esfera_verde_claro
        "celeste" -> R.drawable.esfera_celeste
        "rosa" -> R.drawable.esfera_rosa
        "rojo" -> R.drawable.esfera_rojo
        "naranja" -> R.drawable.esfera_naranja
        "amarillo" -> R.drawable.esfera_amarillo
        "cafe" -> R.drawable.esfera_cafe
        else -> R.drawable.esfera_verde
    }
    fun listo(c: Context) = url(c).isNotEmpty() && token(c).isNotEmpty()

    /** Clave de la API de Claude para el «modo sin Mac» (vacía = desactivado). */
    fun claveGemini(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("clave_gemini", "") ?: ""
    fun guardarClaveGemini(c: Context, clave: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("clave_gemini", clave.trim()).apply()
    }
    fun claveClaude(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("clave_claude", "") ?: ""
    fun guardarClaveClaude(c: Context, clave: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("clave_claude", clave.trim()).apply()
    }

    /** Token de GitHub (solo del repo VIERNES): biblioteca y Viernes de la nube sin el Mac (vacío = desactivado). */
    fun github(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("github", "") ?: ""
    fun guardarGithub(c: Context, t: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("github", t.trim()).apply()
    }

    /** Nombre actual (para textos fuera de una pantalla). */
    val N: String get() = nombre(ViernesApp.ctx)

    /** Nombre que la persona le puso a su asistente (por defecto «Viernes»). */
    fun nombre(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("nombre", "")?.ifBlank { "Viernes" } ?: "Viernes"
    fun guardarNombre(c: Context, n: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("nombre", n.trim()).apply()
    }

    /** Su repositorio de GitHub («usuario/repo»); vacío = sin GitHub. */
    fun repo(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("repo", "") ?: ""
    fun guardarRepo(c: Context, r: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("repo", r.trim().trim('/')).apply()
    }

    /** «ordenador» (piensa con su ordenador) o «movil» (solo lo básico, sin IA). */
    fun modo(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("modo", "movil") ?: "movil"
    fun guardarModo(c: Context, m: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("modo", m).apply()
    }

    /** Cómo se llama la persona (para saludarla). Vacío = no lo dijo. */
    fun usuario(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("usuario", "") ?: ""
    fun guardarUsuario(c: Context, n: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("usuario", n.trim()).apply()
    }

    /** «Recuerda que…» sin IA: se guarda solo en este móvil, con la fecha. */
    fun recuerdos(c: Context): List<String> = try {
        val a = org.json.JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("recuerdos", "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (_: Exception) { emptyList() }
    fun guardarRecuerdos(c: Context, l: List<String>) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("recuerdos", org.json.JSONArray(l.takeLast(200)).toString()).apply()
    }

    /** ¿Ya pasó por los primeros pasos? */
    fun bienvenidaHecha(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("bienvenida", false)
    fun guardarBienvenida(c: Context, v: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("bienvenida", v).apply()
    }

    /**
     * Lee el QR que muestra el ordenador al ejecutar «conectar móvil».
     * Formato: JSON {"v":1,"nombre":"…","url":"http://100.x.y.z:8766","token":"…","repo":"usuario/repo","github":"…"}
     * Devuelve el nombre si es válido, o null si el QR no es de Viernes Orb.
     */
    fun aplicarQR(c: Context, texto: String): String? = try {
        val j = org.json.JSONObject(texto.trim())
        val url = j.optString("url"); val token = j.optString("token")
        if (j.optInt("v") != 1 || !url.startsWith("http") || token.isBlank()) null
        else {
            guardar(c, url, token); guardarModo(c, "ordenador")
            if (j.optString("nombre").isNotBlank()) guardarNombre(c, j.optString("nombre"))
            if (j.optString("repo").isNotBlank()) guardarRepo(c, j.optString("repo"))
            if (j.optString("github").isNotBlank()) guardarGithub(c, j.optString("github"))
            nombre(c)
        }
    } catch (_: Exception) { null }

    /** ¿Lee en voz alta las respuestas en la pantalla de escribir? */
    fun vozEnChat(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("voz_chat", true)
    fun guardarVozEnChat(c: Context, v: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("voz_chat", v).apply()
    }
}
