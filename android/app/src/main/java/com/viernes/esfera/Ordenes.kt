package com.viernes.esfera

import java.text.Normalizer

/**
 * Órdenes de voz que la esfera resuelve sola, sin preguntar al Mac (funcionan aunque esté dormido):
 * "ponte rosa", "cambia de color a celeste", "cambia de color" (al siguiente), "ponte en estilo Lino".
 */
object Ordenes {
    sealed class Orden {
        data class Color(val clave: String) : Orden()
        data class Estilo(val clave: String) : Orden()
        data class Musica(val busqueda: String) : Orden()
        data class App(val nombre: String) : Orden()
        object Hora : Orden()
        object Fecha : Orden()
        data class Agenda(val desdeDias: Int, val dias: Int) : Orden()
        data class Apuntar(val evento: Fechas.Evento) : Orden()
        object DeshacerEvento : Orden()
        data class Linterna(val encender: Boolean) : Orden()
        data class Alarma(val hora: Int, val minuto: Int) : Orden()
        data class Temporizador(val segundos: Int) : Orden()
        // nuevas (0.2): sin IA y casi todas sin internet
        data class Cuenta(val respuesta: String) : Orden()
        data class Media(val tecla: Int, val dicho: String) : Orden()
        data class Volumen(val subir: Boolean) : Orden()
        data class Ir(val destino: String) : Orden()
        data class Buscar(val busqueda: String) : Orden()
        data class Clima(val lugar: String) : Orden()
        data class Oido(val encender: Boolean) : Orden()
    }

    /** Habilidades nuevas: cuentas, música (pausa/siguiente), volumen, navegar, buscar, el tiempo y el oído. */
    private fun extra(t: String, dicho: String): Orden? {
        Calculadora.responder(dicho)?.let { return Orden.Cuenta(it) }
        when {
            Regex("\\b(pausa|pausar|pausala|para la (musica|cancion)|deten la (musica|cancion)|detén la musica|quita la musica|silencia la musica)\\b").containsMatchIn(t) ->
                return Orden.Media(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, "En pausa.")
            Regex("\\b(siguiente cancion|la siguiente|pasa (la )?cancion|salta (la )?cancion|otra cancion|cambia (de |la )?cancion)\\b").containsMatchIn(t) ->
                return Orden.Media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT, "Siguiente canción.")
            Regex("\\b(cancion anterior|la anterior|vuelve a la cancion anterior)\\b").containsMatchIn(t) ->
                return Orden.Media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Canción anterior.")
            Regex("^(reanuda|continua|sigue con) (la )?(musica|cancion)|^(dale play|play)$").containsMatchIn(t) ->
                return Orden.Media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY, "Seguimos.")
            Regex("\\b(sube|subele|aumenta) (el |la )?(volumen|musica)\\b|\\bmas alto\\b").containsMatchIn(t) -> return Orden.Volumen(true)
            Regex("\\b(baja|bajale|disminuye) (el |la )?(volumen|musica)\\b|\\bmas bajo\\b").containsMatchIn(t) -> return Orden.Volumen(false)
            Regex("\\b(deja de escuchar(me)?|no me escuches|apaga el oido|desactiva el oido)\\b").containsMatchIn(t) -> return Orden.Oido(false)
            Regex("\\b(escuchame siempre|enciende el oido|activa el oido)\\b").containsMatchIn(t) -> return Orden.Oido(true)
        }
        Regex("^(llevame|llevarme|como llego|como voy|navega|ruta|indicaciones para ir) (a|al|hasta|hacia) (.+)$").find(t)?.let {
            return Orden.Ir((if (it.groupValues[2] == "al") "el " else "") + it.groupValues[3])
        }
        Regex("^(busca(me)?|googlea|buscame) (en (google|internet|la web) )?(.+?)( en (google|internet|la web))?$").find(t)?.let {
            if (it.groupValues[3].isNotEmpty() || it.groupValues[6].isNotEmpty() || it.groupValues[1] == "googlea")
                return Orden.Buscar(it.groupValues[5])
        }
        if (Regex("\\b(que tiempo hace|como esta el (tiempo|clima)|el clima|el tiempo (de )?(hoy|manana)|va a llover|hace frio|hace calor|que temperatura)\\b").containsMatchIn(t)) {
            val lugar = Regex("\\ben ([a-zñ ]+?)( hoy| ahora| manana)?$").find(t)?.groupValues?.get(1) ?: ""
            return Orden.Clima(lugar)
        }
        return null
    }

    /** Quita "hola/oye viernes" del principio y "por favor" del final. */
    private fun sinCortesia(t: String) = t
        .replace(Regex("^((hola|oye|ey),? )?(viernes|${Regex.escape(normal(Config.N))}),? "), "")
        .replace(Regex("^(hola|oye|hey|hello),? "), "")
        .replace(Regex(",? (por favor|porfa|porfavor|porfi)$"), "").trim()

    private val NUMEROS = mapOf(
        "un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6,
        "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "quince" to 15,
        "veinte" to 20, "media" to 30, "treinta" to 30, "cuarenta" to 40, "cuarenta y cinco" to 45,
    )
    private fun numero(s: String): Int? = s.trim().toIntOrNull() ?: NUMEROS[s.trim()]
    private const val NUM = "(\\d+|un|una|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|quince|veinte|treinta|cuarenta y cinco|cuarenta)"

    /** Cosas del propio móvil que no necesitan cerebro: hora, fecha, linterna, alarmas, temporizadores. */
    private fun movil(t: String): Orden? {
        if (Regex("\\b(que hora es|que horas son|dime la hora|me dices la hora|la hora)$").containsMatchIn(t)) return Orden.Hora
        if (Regex("\\b(que dia es hoy|a que dia estamos|que fecha es( hoy)?|a cuanto estamos|dime la fecha|que dia es)$").containsMatchIn(t)) return Orden.Fecha
        // "¿qué tengo hoy?", "¿tengo algo mañana?", "mi agenda de esta semana", "¿qué hay en mi calendario?"
        if (Regex("\\b(que tengo|tengo algo|tengo planes|que hay en mi (calendario|agenda)|mi (calendario|agenda)|mis (eventos|citas|planes)|que planes tengo|algun evento|alguna cita)\\b").containsMatchIn(t)
            && !Regex("\\b(mac|pendientes|recordatorios?)\\b").containsMatchIn(t)) {
            return when {
                Regex("\\b(semana|proximos dias)\\b").containsMatchIn(t) -> Orden.Agenda(0, 7)
                Regex("\\bpasado manana\\b").containsMatchIn(t) -> Orden.Agenda(2, 1)
                Regex("\\bmanana\\b").containsMatchIn(t) -> Orden.Agenda(1, 1)
                else -> Orden.Agenda(0, 1)
            }
        }
        if (Regex("\\b(linterna|luz|flash|lampara)\\b").containsMatchIn(t) && !Regex("\\b(de la casa|del cuarto|de la sala|de la cocina)\\b").containsMatchIn(t)) {
            if (Regex("\\b(apaga|apagar|apagame|quita|desactiva)\\b").containsMatchIn(t)) return Orden.Linterna(false)
            if (Regex("\\b(enciende|encender|enciendeme|prende|prendeme|pon|ponme|activa)\\b").containsMatchIn(t)) return Orden.Linterna(true)
        }
        // "pon un temporizador de 5 minutos", "avísame en 10 minutos", "temporizador de media hora"
        if (Regex("\\b(temporizador|cuenta atras|avisame en|cronometro de)\\b").containsMatchIn(t)) {
            if (Regex("\\bmedia hora\\b").containsMatchIn(t)) return Orden.Temporizador(30 * 60)
            Regex("$NUM (hora|horas|minuto|minutos|segundo|segundos)\\b").find(t)?.let {
                val n = numero(it.groupValues[1]) ?: return null
                val u = it.groupValues[2]
                return Orden.Temporizador(n * when { u.startsWith("hora") -> 3600; u.startsWith("minuto") -> 60; else -> 1 })
            }
        }
        // "pon una alarma a las 7", "despiértame a las 6 y media", "alarma a las 7:30 de la tarde"
        if (Regex("\\b(alarma|despiertame|despertador)\\b").containsMatchIn(t)) {
            val m = Regex("a las? $NUM(?:[:.](\\d{2})| y (media|cuarto|$NUM))?").find(t) ?: return null
            var h = numero(m.groupValues[1]) ?: return null
            val min = when {
                m.groupValues[2].isNotEmpty() -> m.groupValues[2].toInt()
                m.groupValues[3] == "media" -> 30
                m.groupValues[3] == "cuarto" -> 15
                m.groupValues[3].isNotEmpty() -> numero(m.groupValues[3]) ?: 0
                else -> 0
            }
            if (Regex("\\b(de la tarde|de la noche|pm)\\b").containsMatchIn(t) && h < 12) h += 12
            if (h > 23 || min > 59) return null
            return Orden.Alarma(h, min)
        }
        return null
    }

    /**
     * "abre Claude", "ábreme WhatsApp", "¿me abres Instagram?", "quiero abrir Spotify", "puedes abrirme la app de X"
     * → abre esa app del MÓVIL (no si dice "en el Mac").
     */
    private fun app(t: String): Orden? {
        if (Regex("\\b(mac|ordenador|computadora|compu)\\b").containsMatchIn(t)) return null
        val m = Regex("^(me )?(abre|abreme|abres|abrir|abrirme|lanza|entra en|entra a)\\b( la app( de)?| la aplicacion( de)?| el| la)? (.+)$")
            .find(t.replace(Regex("^(puedes|podrias|me puedes|quiero|necesito|quisiera) "), ""))
            ?: return null
        return Orden.App(m.groupValues[6].substringBefore(" y ").trim())
    }

    /** Nombre hablado → clave de color. El orden importa: "verde claro" antes que "verde". */
    private val NOMBRES = listOf(
        "verde (claro|clarito|lima|limon)" to "verde_claro",
        "azul (claro|clarito|cielo)|celeste|turquesa" to "celeste",
        "verde" to "verde",
        "blanc[oa]" to "blanco",
        "indigo|azul|morad[oa]|lila|violeta" to "indigo",
        "rosa|rosad[oa]|fucsia" to "rosa",
        "roj[oa]" to "rojo",
        "naranja|anaranjad[oa]" to "naranja",
        "amarill[oa]|dorad[oa]" to "amarillo",
        "cafe|marron|chocolate" to "cafe",
    ).map { (re, k) -> Regex("\\b($re)\\b") to k }

    /** "ponte rosa" basta; con otros verbos ("pon", "cambia") hace falta decir "color" o "esfera". */
    private val VERBO = Regex("^(viernes,? )?(ponte|cambiate|vuelvete|hazte|pintate)\\b")

    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("[¿?¡!.]"), "").trim()

    private const val GENEROS = "reggaeton|regueton|salsa|bachata|cumbia|merengue|lofi|lo-fi|jazz|rock|pop|trap|rap|" +
        "clasica|boleros?|baladas?|techno|house|electronica|k-?pop|corridos|rancheras?|flamenco|bossa nova|villancicos"

    /**
     * Música en el MÓVIL: "ponme música de Bad Bunny", "pon Flowers en YouTube", "quiero escuchar lo-fi",
     * "pon reggaetón", "busca X en YouTube", "abre YouTube"…  Si dice "en el Mac" no se toca: eso lo hace el Mac.
     */
    private fun musica(t: String): Orden? {
        if (Regex("\\ben (el|la|mi) (mac|ordenador|computadora|compu)\\b").containsMatchIn(t)) return null
        val t2 = t.replace(Regex("^(viernes,? |oye viernes,? )"), "")
            // "abre YouTube y pon X", "entra en YouTube y busca X" → lo de después de la "y"
            .replace(Regex("^(me )?(abre|abreme|abres|abrir|entra en|entra a|ve a|vete a) (el |la app de )?youtube y (me )?"), "")
        if (Regex("^(me )?(abre|abreme|abres|pon|ponme) (el |la app de )?youtube$").containsMatchIn(t2)) return Orden.Musica("")
        Regex("^busca(me)? (.+?) (en|por) youtube$").find(t2)?.let { return Orden.Musica(limpiar(it.groupValues[2])) }
        Regex("^busca(me)? en youtube (.+)$").find(t2)?.let { return Orden.Musica(limpiar(it.groupValues[2])) }
        val m = Regex("^(ponme|pon|reproduce|reproduceme|quiero escuchar|quiero oir|me pones|puedes poner(me)?|busca|buscame)\\s+(.+)").find(t2)
            ?: return null
        val pideMusica = Regex("\\b(musica|cancion|canciones|youtube|playlist|album|disco|$GENEROS)\\b").containsMatchIn(t) ||
            Regex("^(reproduce|reproduceme|quiero escuchar|quiero oir)").containsMatchIn(t2)
        if (!pideMusica) return null
        return Orden.Musica(limpiar(m.groupValues[3]).ifEmpty { "musica" })
    }

    private fun limpiar(q: String) = q.replace(Regex("\\b(en youtube|por youtube|de youtube)\\b"), " ")
        .replace(Regex("^(un poco de |algo de |alguna |algun |una |un |la |el |las |los )"), "")
        .replace(Regex("^(musica|cancion|canciones|playlist|album|disco)( de| del)?\\s*"), "")
        .replace(Regex("\\s+"), " ").trim()
        .replace(Regex("^(a|al) "), "")   // "pon en YouTube a Fran Aliss" → "Fran Aliss"

    /** Si el Mac no contesta y la frase empieza por "pon…", se intenta como música en el móvil. */
    fun musicaSinMac(dicho: String): Orden.Musica? {
        val t = normal(dicho).replace(Regex("^(viernes,? |oye viernes,? )"), "")
        val m = Regex("^(ponme|pon|reproduce|reproduceme)\\s+(.+)").find(t) ?: return null
        return Orden.Musica(limpiar(m.groupValues[2]).ifEmpty { "musica" })
    }

    fun entender(dicho: String, colorActual: String): Orden? {
        val t = normal(dicho).replace(",", "").let(::sinCortesia)
        Fechas.entender(dicho.trim())?.let { return Orden.Apuntar(it) }
        if (Regex("\\b(borra|quita|cancela|deshaz|elimina)\\b.*\\b(ultimo evento|evento que (acabas de|has) (apuntar|apuntado|crear|creado)|lo que (acabas de|has) (apuntar|apuntado|anotar|anotado)|eso del calendario|del calendario lo ultimo)\\b").containsMatchIn(t))
            return Orden.DeshacerEvento
        musica(t)?.let { return it }
        app(t)?.let { return it }
        movil(t)?.let { return it }
        extra(t, dicho)?.let { return it }
        if (t.split(Regex("\\s+")).size > 10) return null // frases largas: eso es para el cerebro
        // Estilo de la app
        Regex("\\b(estilo|modo|tema)( de)? (grafito|lino|pizarra|papel)\\b").find(t)?.let {
            return Orden.Estilo(it.groupValues[3])
        }
        val pideColor = t.contains("color") || t.contains("esfera") || VERBO.containsMatchIn(t)
        if (!pideColor) return null
        NOMBRES.firstOrNull { it.first.containsMatchIn(t) }?.let { return Orden.Color(it.second) }
        // "cambia de color" sin decir cuál → el siguiente de la lista
        if (t.contains("color") && Regex("\\b(cambia|cambiate|cambiar|otro)\\b").containsMatchIn(t)) {
            val claves = Config.COLORES.map { it.first }
            return Orden.Color(claves[(claves.indexOf(colorActual) + 1) % claves.size])
        }
        return null
    }
}
