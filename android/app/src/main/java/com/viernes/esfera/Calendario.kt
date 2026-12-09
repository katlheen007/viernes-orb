package com.viernes.esfera

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Lee (solo lectura) el calendario del MÓVIL: Google y cualquier cuenta sincronizada. Funciona sin Mac ni internet. */
object Calendario {
    fun permiso(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Eventos desde `desdeDias` (0 = hoy, 1 = mañana) durante `dias` días, ya en frases para decir en voz alta. */
    fun resumen(c: Context, desdeDias: Int, dias: Int): String {
        val ini = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, desdeDias)
        }
        val fin = (ini.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, dias) }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, ini.timeInMillis); ContentUris.appendId(it, fin.timeInMillis)
        }.build()
        val cols = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY)
        val eventos = mutableListOf<Triple<String, Long, Boolean>>()
        c.contentResolver.query(uri, cols, "${CalendarContract.Instances.VISIBLE} = 1", null,
            "${CalendarContract.Instances.BEGIN} ASC")?.use { cur ->
            while (cur.moveToNext()) eventos += Triple(cur.getString(0) ?: "un evento sin título", cur.getLong(1), cur.getInt(2) == 1)
        }
        val cuando = when { dias > 1 -> "esta semana"; desdeDias == 1 -> "mañana"; else -> "hoy" }
        if (eventos.isEmpty()) return "No tienes nada en el calendario $cuando. ¡Día libre!"
        val es = Locale("es")
        val fDia = SimpleDateFormat("EEEE d", es)
        val fHora = SimpleDateFormat("H:mm", es)
        val partes = eventos.take(8).map { (titulo, inicio, todoElDia) ->
            // los eventos de todo el día vienen en UTC: la hora no importa, solo el día
            val dia = if (dias > 1) "el ${fDia.format(inicio + if (todoElDia) java.util.TimeZone.getDefault().getOffset(inicio).let { -it.toLong() } else 0)} " else ""
            if (todoElDia) "${dia}$titulo, todo el día" else "${dia}a las ${fHora.format(inicio)} $titulo"
        }
        val extra = if (eventos.size > 8) " y ${eventos.size - 8} cosas más" else ""
        val n = eventos.size
        return "${cuando.replaceFirstChar { it.uppercase() }} tienes ${if (n == 1) "una cosa" else "$n cosas"}: ${partes.joinToString("; ")}$extra."
    }

    fun permisoEscribir(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Calendarios donde se puede escribir: (id, "nombre · cuenta"). El principal de cada cuenta, primero. */
    fun escribibles(c: Context): List<Pair<Long, String>> {
        val r = mutableListOf<Triple<Long, String, Boolean>>()
        c.contentResolver.query(CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.IS_PRIMARY),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1",
            null, "${CalendarContract.Calendars._ID} ASC")?.use { cur ->
            while (cur.moveToNext()) {
                val nombre = cur.getString(1) ?: ""; val cuenta = cur.getString(2) ?: ""
                r += Triple(cur.getLong(0), if (nombre == cuenta) cuenta else "$nombre · $cuenta", cur.getInt(3) == 1)
            }
        }
        return r.sortedByDescending { it.third }.map { it.first to it.second }
    }

    private const val PREFS = "calendario"
    fun elegido(c: Context): Long? {
        val guardado = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("id", -1)
        val lista = escribibles(c)
        return lista.firstOrNull { it.first == guardado }?.first ?: lista.firstOrNull()?.first
    }
    fun elegir(c: Context, id: Long) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("id", id).apply()

    /** Apunta un evento (con aviso 30 min antes; los de todo el día, a las 9 de la mañana). Devuelve su id o null. */
    fun apuntar(c: Context, titulo: String, inicio: Calendar, minutos: Int, todoElDia: Boolean): Long? {
        val cal = elegido(c) ?: return null
        val v = android.content.ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, cal)
            put(CalendarContract.Events.TITLE, titulo.replaceFirstChar { it.uppercase() })
            if (todoElDia) {
                // los eventos de todo el día van en UTC, de medianoche a medianoche
                val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                    clear(); set(inicio.get(Calendar.YEAR), inicio.get(Calendar.MONTH), inicio.get(Calendar.DAY_OF_MONTH))
                }
                put(CalendarContract.Events.DTSTART, utc.timeInMillis)
                put(CalendarContract.Events.DTEND, utc.timeInMillis + 24L * 3600_000)
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            } else {
                put(CalendarContract.Events.DTSTART, inicio.timeInMillis)
                put(CalendarContract.Events.DTEND, inicio.timeInMillis + minutos * 60_000L)
                put(CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
            }
            put(CalendarContract.Events.HAS_ALARM, 1)
        }
        val uri = c.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) ?: return null
        val id = ContentUris.parseId(uri)
        c.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, android.content.ContentValues().apply {
            put(CalendarContract.Reminders.EVENT_ID, id)
            put(CalendarContract.Reminders.MINUTES, if (todoElDia) -540 else 30) // -540 = el mismo día a las 9:00
            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
        })
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("ultimo", id).putString("ultimoTitulo", titulo).apply()
        return id
    }

    /** Quita el último evento que apuntó Viernes (por si lo entendió mal). Devuelve su título o null. */
    fun deshacer(c: Context): String? {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getLong("ultimo", -1); if (id < 0) return null
        val n = c.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null)
        val t = p.getString("ultimoTitulo", null)
        p.edit().remove("ultimo").remove("ultimoTitulo").apply()
        return if (n > 0) t else null
    }

    /** Frase para confirmar en voz alta: "el martes 18 a las 17:00". */
    fun cuando(inicio: Calendar, todoElDia: Boolean): String {
        val es = Locale("es")
        val hoy = Calendar.getInstance()
        val dif = ((inicio.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis -
            (hoy.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis) / 86_400_000L
        val dia = when (Math.round(dif.toDouble()).toInt()) {
            0 -> "hoy"; 1 -> "mañana"; 2 -> "pasado mañana"
            else -> "el " + SimpleDateFormat("EEEE d 'de' MMMM", es).format(inicio.time)
        }
        return if (todoElDia) "$dia, todo el día" else "$dia a las ${SimpleDateFormat("H:mm", es).format(inicio.time)}"
    }
}
