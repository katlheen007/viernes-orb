package com.viernes.esfera

import java.text.Normalizer
import java.util.Calendar

/**
 * Entiende «apúntame el dentista el martes a las 5», «anota cita con Lucía mañana a las 10 y media»,
 * «agenda la reunión el 20 de diciembre a las 4 de la tarde», «pon en el calendario cumple de mamá el sábado».
 * Sin hora → evento de todo el día. Hora 1-7 sin «de la mañana» → por la tarde (17:00, no 5 de la madrugada).
 * Si no encuentra el día, devuelve null y la frase se la queda el cerebro (Mac o nube).
 */
object Fechas {
    data class Evento(val titulo: String, val inicio: Calendar, val todoElDia: Boolean, val minutos: Int = 60)

    /** Pasa a minúsculas sin tildes SIN cambiar la longitud, para poder recortar el texto original por las mismas posiciones. */
    private fun plano(o: String) = buildString {
        o.forEach { ch ->
            val b = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
            append(if (b.length != 1 || b[0] in "¿?¡!.,;") ' ' else b[0])
        }
    }

    private const val VERBO = "(apunta|apuntame|apuntalo|anota|anotame|agenda|agendame|agrega|agregame|anade|anademe|" +
        "crea|creame|guarda|guardame|mete|meteme|pon|ponme)"
    private val DISPARO = Regex("^\\s*((hola |oye |ey )?viernes\\s+)?(me )?(puedes |podrias )?$VERBO\\b(( en| a)? (el|mi) (calendario|agenda)( de google)?)?( un evento| una cita| una reunion)?( que| de que)?( tengo)?\\s*")
    private val EN_CALENDARIO = Regex("\\b(en|a|al) (el |mi )?(calendario|agenda)( de google)?\\b")
    private val SEMANA = listOf("domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
        "septiembre", "octubre", "noviembre", "diciembre")
    private val NUMS = mapOf("una" to 1, "un" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5,
        "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12,
        "trece" to 13, "catorce" to 14, "quince" to 15, "veinte" to 20, "treinta" to 30, "primero" to 1)
    private const val N = "(\\d{1,2}|una|un|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|veinte|treinta|primero)"
    private fun num(s: String) = s.toIntOrNull() ?: NUMS[s]

    fun entender(original: String, ahora: Calendar = Calendar.getInstance()): Evento? {
        val p = plano(original)
        val disparo = DISPARO.find(p) ?: return null
        // "pon música…" o "ponme un temporizador" no son eventos: hace falta hablar de calendario o de un día
        val quitar = mutableListOf(disparo.range)
        EN_CALENDARIO.find(p)?.let { quitar += it.range }
        val esPon = Regex("^\\s*((hola |oye |ey )?viernes\\s+)?(me )?(puedes |podrias )?(pon|ponme|mete|meteme|guarda|guardame)\\b").containsMatchIn(p)
        if (esPon && EN_CALENDARIO.find(p) == null) return null

        val dia = (ahora.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        var hayDia = false
        var pistaTarde: Boolean? = null

        // --- hora ---
        var hora: Int? = null; var minuto = 0
        Regex("\\b(a la|a las|alas|para las) $N(?:(?::|\\s)(\\d{2})| y (media|cuarto|$N)| menos (cuarto|$N))?(?: (de la manana|de la tarde|de la noche|del mediodia|am|pm))?\\b").find(p)?.let { m ->
            hora = num(m.groupValues[2])
            when {
                m.groupValues[3].isNotEmpty() -> minuto = m.groupValues[3].toInt()
                m.groupValues[4] == "media" -> minuto = 30
                m.groupValues[4] == "cuarto" -> minuto = 15
                m.groupValues[4].isNotEmpty() -> minuto = num(m.groupValues[4]) ?: 0
                m.groupValues[6].isNotEmpty() -> {
                    val menos = if (m.groupValues[6] == "cuarto") 15 else num(m.groupValues[6]) ?: 0
                    hora = (hora ?: 1) - 1; minuto = 60 - menos
                }
            }
            val q = m.groupValues[8]
            if (q.isNotEmpty()) pistaTarde = q != "de la manana" && q != "am"
            quitar += m.range
        }
        Regex("\\bal mediodia\\b").find(p)?.let { hora = 12; quitar += it.range }
        Regex("\\b(esta tarde|esta noche|en la tarde|por la tarde|en la noche|por la noche)\\b").find(p)?.let { pistaTarde = true; quitar += it.range }
        Regex("\\b(por la manana|en la manana)\\b").find(p)?.let { pistaTarde = false; quitar += it.range }

        // --- día ---  (ojo: "de la mañana" ya se ha tratado como hora; "mañana" solo cuenta suelto)
        val sinHoras = p.replace(Regex("\\b(de la|por la|en la) manana\\b")) { " ".repeat(it.value.length) }
        Regex("\\bpasado manana\\b").find(sinHoras)?.let { dia.add(Calendar.DAY_OF_YEAR, 2); hayDia = true; quitar += it.range }
        if (!hayDia) Regex("\\b(para )?manana\\b").find(sinHoras)?.let { dia.add(Calendar.DAY_OF_YEAR, 1); hayDia = true; quitar += it.range }
        if (!hayDia) Regex("\\b(para )?hoy\\b|\\besta (tarde|noche)\\b").find(p)?.let { hayDia = true; if (it.value.startsWith("para") || it.value.endsWith("hoy")) quitar += it.range }
        if (!hayDia) Regex("\\b(el|este|esta|para el|el proximo|este proximo) (${SEMANA.joinToString("|")})( que viene)?\\b").find(p)?.let { m ->
            val objetivo = SEMANA.indexOf(m.groupValues[2]) + 1 // Calendar.SUNDAY = 1
            var dif = (objetivo - dia.get(Calendar.DAY_OF_WEEK) + 7) % 7
            if (dif == 0) dif = 7
            dia.add(Calendar.DAY_OF_YEAR, dif); hayDia = true; quitar += m.range
        }
        if (!hayDia) Regex("\\b(el|para el|el dia) $N(?: de (${MESES.joinToString("|")}))?\\b").find(p)?.let { m ->
            val d = num(m.groupValues[2]) ?: return@let
            if (d !in 1..31) return@let
            if (m.groupValues[3].isNotEmpty()) {
                dia.set(Calendar.MONTH, MESES.indexOf(m.groupValues[3])); dia.set(Calendar.DAY_OF_MONTH, d)
                if (dia.before(ahora) && !mismoDia(dia, ahora)) dia.add(Calendar.YEAR, 1)
            } else {
                if (d < dia.get(Calendar.DAY_OF_MONTH)) dia.add(Calendar.MONTH, 1)
                dia.set(Calendar.DAY_OF_MONTH, d)
            }
            hayDia = true; quitar += m.range
        }
        // con hora pero sin día → hoy (o mañana si esa hora ya pasó)
        if (!hayDia && hora != null) hayDia = true
        if (!hayDia) return null

        val todoElDia = hora == null
        if (!todoElDia) {
            var h = hora!!
            if (pistaTarde == true && h < 12) h += 12
            if (pistaTarde == null && h in 1..7) h += 12
            if (h > 23 || minuto > 59) return null
            dia.set(Calendar.HOUR_OF_DAY, h); dia.set(Calendar.MINUTE, minuto)
            if (!Regex("\\b(hoy|manana|el|este|esta|para)\\b").containsMatchIn(p.substring(disparo.range.last + 1)) && dia.before(ahora))
                dia.add(Calendar.DAY_OF_YEAR, 1)
        }

        // --- título: el texto original sin el disparo, el día y la hora ---
        val marca = BooleanArray(original.length)
        quitar.forEach { r -> for (i in r) if (i in marca.indices) marca[i] = true }
        var titulo = original.filterIndexed { i, _ -> !marca[i] }
            .replace(Regex("[¿?¡!.]"), " ").replace(Regex("\\s+"), " ").trim()
            .replace(Regex("^(que |de que |tengo |una |un |el |la |los |las |mi |cita: )+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(,| y| para| por favor| porfa)$", RegexOption.IGNORE_CASE), "").trim()
        if (titulo.isEmpty()) return null
        if (Regex("^(cita|reunion|reunión|evento)$", RegexOption.IGNORE_CASE).matches(titulo)) titulo = titulo.lowercase()
        return Evento(titulo, dia, todoElDia)
    }

    private fun mismoDia(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
