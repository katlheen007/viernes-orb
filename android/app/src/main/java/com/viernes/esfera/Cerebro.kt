package com.viernes.esfera

import android.content.Context

/**
 * A quién se le pregunta: 1) al Mac; 2) si está dormido, a Claude por API (solo si hay clave);
 * 3) si no, a la Viernes de la nube por el buzón de GitHub (gratis, tarda unos minutos).
 * Llamar SIEMPRE fuera del hilo principal.
 */
object Cerebro {
    private val CHISTES = listOf(
        "¿Qué le dice una iguana a su hermana gemela? Somos iguanitas. 🦎",
        "¿Por qué el libro de matemáticas está triste? Porque tiene demasiados problemas.",
        "¿Cómo se despiden los químicos? Ácido un placer.",
        "—Doctor, me siento como una cortina. —Pues córrase. 😅",
        "¿Qué hace una abeja en el gimnasio? Zum-ba. 🐝",
        "¿Cuál es el café más peligroso del mundo? El ex-preso. ☕",
        "¿Qué le dijo un techo a otro? Techo de menos.",
        "¿Por qué los pájaros no usan Facebook? Porque ya tienen Twitter. 🐦",
        "¿Qué le dice un gusano a otro? Me voy a dar una vuelta a la manzana. 🍎",
        "¿Cómo se dice pañuelo en japonés? Saka-moko.",
        "Si los zombies se deshacen con el paso del tiempo… ¿zombiodegradables? 🧟",
        "¿Qué hace un perro con un taladro? Taladrando. 🐶",
    )

    sealed class Respuesta {
        data class Ok(val texto: String) : Respuesta()
        /** Se mandó a la nube: la respuesta llegará sola (notificación / pantalla de escribir). */
        object EnLaNube : Respuesta()
        data class Error(val texto: String, val sinMac: Boolean) : Respuesta()
    }

    val A_LA_NUBE = "Tu ordenador no contesta, así que se lo paso a ${Config.N} en la nube. Te aviso en un par de minutos."

    /** ¿Hay algo con IA a lo que preguntar? (ordenador, API o nube) */
    fun conCerebro(c: Context) = (Config.modo(c) == "ordenador" && Config.listo(c)) || Nube.lista(c) || Gemini.lista(c) || Github.listo(c)

    /** Respuesta del modo básico (sin IA): corta, simpática, y siempre con ideas de lo que sí puede hacer. */
    fun local(c: Context, texto: String): String {
        val t = java.text.Normalizer.normalize(texto.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "").replace(Regex("[¿?¡!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        val n = Config.nombre(c)
        val tu = Config.usuario(c).let { if (it.isBlank()) "" else ", $it" }
        // «recuerda que…» / «¿qué te pedí recordar?» / «olvida todo»: memoria del móvil
        Regex("^(oye \\S+ )?(recuerda(me)?|apunta|anota|no olvides) que (.+)$").find(t)?.let {
            val original = Regex("(?i)\\bque\\s+(.+)$").find(texto.trim())?.groupValues?.get(1)?.trim()?.trimEnd('.') ?: it.groupValues[4]
            val hoy = java.text.SimpleDateFormat("d MMM", java.util.Locale("es")).format(java.util.Date())
            Config.guardarRecuerdos(c, Config.recuerdos(c) + "$hoy · $original")
            return "Apuntado 📝 Te lo recuerdo cuando me preguntes «¿qué te pedí recordar?»."
        }
        if (Regex("\\b(que te pedi (que )?recordar|que recuerdas|que tienes apuntado|mis notas|que me apuntaste)\\b").containsMatchIn(t)) {
            val r = Config.recuerdos(c)
            return if (r.isEmpty()) "Todavía no me has pedido recordar nada. Dime «recuerda que…» y lo apunto."
            else "Me pediste recordar: " + r.takeLast(8).joinToString("; ") { it.substringAfter(" · ") } +
                (if (r.size > 8) ". Y ${r.size - 8} cosas más." else ".")
        }
        if (Regex("\\b(olvida|borra) (todo lo que te pedi recordar|todas las notas|lo que te pedi recordar)\\b").containsMatchIn(t)) {
            Config.guardarRecuerdos(c, emptyList()); return "Hecho, lo he olvidado todo. 🫧"
        }
        if (Regex("\\b(cuentame|dime|cuenta|sabes) (un |algun |otro )?chiste\\b|\\bhazme reir\\b").containsMatchIn(t)) return CHISTES.random()
        fun hay(vararg p: String) = p.any { Regex("\\b$it\\b").containsMatchIn(t) }
        val ideas = listOf("«enciende la linterna»", "«pon lo-fi en YouTube»", "«alarma a las 7»", "«abre WhatsApp»",
            "«temporizador de 10 minutos»", "«¿qué tengo hoy?»", "«ponte rosa»").shuffled().take(3).joinToString(", ")
        return when {
            hay("como te llamas", "quien eres", "tu nombre", "what s your name", "who are you") ->
                "Me llamo $n 😊 Soy tu asistente. Ahora estoy en modo básico, sin IA."
            hay("hola", "holi", "buenas", "hey", "hello", "hi", "buenos dias", "buenas tardes", "buenas noches", "que tal") ->
                "¡Hola$tu! Soy $n. Pídeme cosas del móvil, por ejemplo $ideas."
            hay("como estas", "how are you") -> "¡Muy bien, lista para ayudarte! Prueba con $ideas."
            hay("que sabes hacer", "que puedes hacer", "ayuda", "help", "que haces") ->
                "Sin IA puedo: la hora, alarmas y temporizadores, linterna, abrir apps, música en YouTube (y pausarla o pasar de canción), " +
                "el volumen, el tiempo, cuentas, llevarte a un sitio, buscar en Google, tu calendario, recordar cosas y contarte chistes. " +
                "Para charlar de todo, dame IA en Ajustes."
            hay("gracias", "thank you", "thanks") -> "¡De nada! 💛"
            hay("adios", "chao", "hasta luego", "bye") -> "¡Hasta luego! Aquí estaré."
            hay("te quiero", "te amo") -> "¡Y yo a ti! 🥹"
            else -> "Uy, eso aún no lo sé hacer sin IA 😅 Prueba con $ideas. " +
                "Si quieres que charle de todo, dame IA en Ajustes → «Otras formas de conectarme»."
        }
    }

    fun preguntar(c: Context, texto: String, mensajeId: String): Respuesta {
        if (!conCerebro(c)) return Respuesta.Ok(local(c, texto))
        val r = if (Config.listo(c)) Mac.preguntar(c, texto) else Mac.Resultado.Error(Mac.DORMIDA)
        if (r is Mac.Resultado.Ok) return Respuesta.Ok(r.texto)
        val error = (r as Mac.Resultado.Error).texto
        if (error != Mac.DORMIDA) return Respuesta.Error(error, false)
        if (Nube.lista(c)) {
            return when (val n = Nube.preguntar(c, texto)) {
                is Mac.Resultado.Ok -> Respuesta.Ok(n.texto)
                is Mac.Resultado.Error -> Respuesta.Error(n.texto, true)
            }
        }
        if (Gemini.lista(c)) {
            return when (val g = Gemini.preguntar(c, texto)) {
                is Mac.Resultado.Ok -> Respuesta.Ok(g.texto)
                is Mac.Resultado.Error -> Respuesta.Error(g.texto, true)
            }
        }
        if (Github.listo(c)) {
            return if (Buzon.enviar(c, texto, mensajeId)) Respuesta.EnLaNube
            else Respuesta.Error("Tu ordenador no contesta y no consigo llegar a la nube. ¿Tienes internet?", true)
        }
        return Respuesta.Error(Mac.DORMIDA, true)
    }
}
