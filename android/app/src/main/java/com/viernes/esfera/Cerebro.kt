package com.viernes.esfera

import android.content.Context

/**
 * A quién se le pregunta: 1) al Mac; 2) si está dormido, a Claude por API (solo si hay clave);
 * 3) si no, a la Viernes de la nube por el buzón de GitHub (gratis, tarda unos minutos).
 * Llamar SIEMPRE fuera del hilo principal.
 */
object Cerebro {
    sealed class Respuesta {
        data class Ok(val texto: String) : Respuesta()
        /** Se mandó a la nube: la respuesta llegará sola (notificación / pantalla de escribir). */
        object EnLaNube : Respuesta()
        data class Error(val texto: String, val sinMac: Boolean) : Respuesta()
    }

    val A_LA_NUBE = "Tu ordenador no contesta, así que se lo paso a ${Config.N} en la nube. Te aviso en un par de minutos."

    /** ¿Hay algo con IA a lo que preguntar? (ordenador, API o nube) */
    fun conCerebro(c: Context) = (Config.modo(c) == "ordenador" && Config.listo(c)) || Nube.lista(c) || Github.listo(c)

    /** Respuesta del modo básico (sin IA): corta, simpática, y siempre con ideas de lo que sí puede hacer. */
    fun local(c: Context, texto: String): String {
        val t = java.text.Normalizer.normalize(texto.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "").replace(Regex("[¿?¡!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        val n = Config.nombre(c)
        fun hay(vararg p: String) = p.any { Regex("\\b$it\\b").containsMatchIn(t) }
        val ideas = listOf("«enciende la linterna»", "«pon lo-fi en YouTube»", "«alarma a las 7»", "«abre WhatsApp»",
            "«temporizador de 10 minutos»", "«¿qué tengo hoy?»", "«ponte rosa»").shuffled().take(3).joinToString(", ")
        return when {
            hay("como te llamas", "quien eres", "tu nombre", "what s your name", "who are you") ->
                "Me llamo $n 😊 Soy tu asistente. Ahora estoy en modo básico, sin IA."
            hay("hola", "holi", "buenas", "hey", "hello", "hi", "buenos dias", "buenas tardes", "buenas noches", "que tal") ->
                "¡Hola! Soy $n. Pídeme cosas del móvil, por ejemplo $ideas."
            hay("como estas", "how are you") -> "¡Muy bien, lista para ayudarte! Prueba con $ideas."
            hay("que sabes hacer", "que puedes hacer", "ayuda", "help", "que haces") ->
                "Sin IA puedo: decirte la hora y la fecha, poner alarmas y temporizadores, encender la linterna, abrir apps, " +
                "poner música en YouTube, ver y apuntar en tu calendario, y cambiar mi color. Para charlar de todo, dame IA en Ajustes."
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
        if (Github.listo(c)) {
            return if (Buzon.enviar(c, texto, mensajeId)) Respuesta.EnLaNube
            else Respuesta.Error("Tu ordenador no contesta y no consigo llegar a la nube. ¿Tienes internet?", true)
        }
        return Respuesta.Error(Mac.DORMIDA, true)
    }
}
