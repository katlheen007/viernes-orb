package com.viernes.esfera

import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class FechasTest {
    // viernes 13 de noviembre de 2026, 10:30
    private val ahora = Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, 13, 10, 30) }
    private val f = SimpleDateFormat("EEE yyyy-MM-dd HH:mm", Locale("es"))

    private fun ver(frase: String): String {
        val e = Fechas.entender(frase, ahora.clone() as Calendar) ?: return "null"
        return "«${e.titulo}» ${if (e.todoElDia) f.format(e.inicio.time).substring(0, 14) + " todo el día" else f.format(e.inicio.time)}"
    }

    @Test fun frases() {
        val casos = listOf(
            "Apúntame el dentista el martes a las 5" to "«dentista» mar 2026-11-17 17:00",
            "anota cita con Lucía mañana a las 10 y media" to "«cita con Lucía» sáb 2026-11-14 10:30",
            "agenda la reunión de Farmacia Contreras el 20 de diciembre a las 4 de la tarde" to "«reunión de Farmacia Contreras» dom 2026-12-20 16:00",
            "pon en el calendario cumple de mamá el sábado" to "«cumple de mamá» sáb 2026-11-14 todo el día",
            "Oye Viernes, apunta que tengo grabación el viernes a las 9 de la mañana" to "«grabación» vie 2026-11-20 09:00",
            "apúntame llamar a Lucía a las 6" to "«llamar a Lucía» vie 2026-11-13 18:00",
            "anota entrega del reel pasado mañana" to "«entrega del reel» dom 2026-11-15 todo el día",
            "agéndame clase de yoga el 3 a las 7 de la noche" to "«clase de yoga» jue 2026-12-03 19:00",
            "apunta médico a las 9" to "«médico» sáb 2026-11-14 09:00",
            "pon música de Bad Bunny" to "null",
            "ponme un temporizador de 5 minutos" to "null",
            "apúntame que tengo que comprar leche" to "null",
        )
        val fallos = casos.mapNotNull { (frase, esperado) ->
            val r = ver(frase); println("$frase → $r"); if (r != esperado) "$frase\n   esperado $esperado\n   salió    $r" else null
        }
        if (fallos.isNotEmpty()) throw AssertionError(fallos.joinToString("\n"))
    }
}
