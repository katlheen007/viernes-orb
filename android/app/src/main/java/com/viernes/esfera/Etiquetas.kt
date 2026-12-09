package com.viernes.esfera

/** Lo que viene entre [[…]] en las respuestas del cerebro (Mac o nube), y trocear textos para la voz. */
object Etiquetas {
    data class Doc(val ruta: String, val ref: String = "main") {
        val nombre get() = ruta.substringAfterLast('/')
    }

    private val DOC = Regex("\\[\\[DOC:\\s*(.*?)]]")

    /** Separa los documentos ([[DOC: ruta]]) del texto que se lee en voz alta. */
    fun docs(texto: String, ref: String = "main"): Pair<String, List<Doc>> {
        val docs = DOC.findAll(texto).map { Doc(it.groupValues[1].trim().removePrefix("./"), ref) }.filter { it.ruta.isNotEmpty() }.toList()
        return DOC.replace(texto, "").trim() to docs
    }

    /** [[EVENTO: título | AAAA-MM-DD HH:MM | minutos]] o [[EVENTO: título | AAAA-MM-DD]] (todo el día). */
    fun evento(tag: String): Fechas.Evento? {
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

    /** Parte el texto en frases y las junta en trozos de hasta `maximo` caracteres (los textos largos de golpe se cortaban). */
    fun trocear(t: String, maximo: Int): List<String> {
        val frases = t.trim().split(Regex("(?<=[.!?…;:])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val trozos = mutableListOf<String>()
        val actual = StringBuilder()
        for (f in frases) {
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

    /** Quita markdown y etiquetas para leerlo en voz alta. */
    fun paraVoz(t: String) = t.replace(Regex("\\[\\[.*?]]"), "").replace(Regex("[*_#`>]+"), "").trim()
}
