package com.viernes.esfera

import android.app.Activity
import android.content.Intent
import android.provider.AlarmClock

/**
 * Hace las órdenes del móvil (linterna, YouTube, apps, hora, alarmas…) desde cualquier pantalla:
 * así escribir y hablar hacen exactamente lo mismo. Llamar FUERA del hilo principal (YouTube usa internet).
 */
object Acciones {
    /** Lo que hay que contestar y, si toca, qué abrir después. */
    class Hecho(val texto: String, val abrir: Intent? = null)

    /** «enciende la linterna y pon música» → dos órdenes, pero solo si TODAS las partes son órdenes del móvil. */
    fun ordenes(c: Activity, dicho: String): List<Ordenes.Orden> {
        val color = Config.color(c)
        val partes = dicho.split(Regex("\\s*(,\\s*)?\\b(y luego|y despues|y después|y también|y tambien|y)\\b\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.size > 1) {
            val todas = partes.map { Ordenes.entender(it, color) }
            if (todas.all { it != null }) return todas.filterNotNull()
        }
        return listOfNotNull(Ordenes.entender(dicho, color))
    }

    fun hacer(a: Activity, o: Ordenes.Orden): Hecho = when (o) {
        is Ordenes.Orden.Linterna -> {
            val ok = try {
                val cm = a.getSystemService(android.hardware.camera2.CameraManager::class.java)
                val id = cm.cameraIdList.first {
                    cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                cm.setTorchMode(id, o.encender); true
            } catch (_: Exception) { false }
            Hecho(if (!ok) "No consigo usar la linterna." else if (o.encender) "Linterna encendida 🔦" else "Linterna apagada.")
        }
        is Ordenes.Orden.Musica -> {
            val uri = Youtube.primerVideo(o.busqueda)
            if (uri == null) Hecho("No consigo llegar a YouTube. ¿Tienes internet?")
            else Hecho("Te pongo ${o.busqueda} en YouTube ▶️", Intent(Intent.ACTION_VIEW, uri))
        }
        is Ordenes.Orden.App -> {
            val app = Apps.buscar(a, o.nombre)
            if (app == null) Hecho("No encuentro ninguna app que se llame ${o.nombre} en tu móvil.")
            else Hecho("Te abro ${app.first}.", app.second)
        }
        is Ordenes.Orden.Hora -> Hecho("Son las " + java.text.SimpleDateFormat("H:mm", java.util.Locale("es")).format(java.util.Date()) + ".")
        is Ordenes.Orden.Fecha -> Hecho("Hoy es " + java.text.SimpleDateFormat("EEEE d 'de' MMMM", java.util.Locale("es")).format(java.util.Date()) + ".")
        is Ordenes.Orden.Agenda ->
            if (!Calendario.permiso(a)) Hecho("Para ver tu calendario necesito permiso: dámelo en Ajustes y vuelve a preguntarme.")
            else Hecho(try { Calendario.resumen(a, o.desdeDias, o.dias) } catch (_: Exception) { "No consigo leer tu calendario." })
        is Ordenes.Orden.Apuntar ->
            if (!Calendario.permisoEscribir(a)) Hecho("Para apuntar en tu calendario necesito permiso: dámelo en Ajustes y vuelve a pedírmelo.")
            else {
                val e = o.evento
                val id = try { Calendario.apuntar(a, e.titulo, e.inicio, e.minutos, e.todoElDia) } catch (_: Exception) { null }
                Hecho(if (id == null) "No consigo apuntarlo en tu calendario."
                    else "Apuntado: ${e.titulo}, ${Calendario.cuando(e.inicio, e.todoElDia)}. Si está mal, dime «borra el último evento».")
            }
        is Ordenes.Orden.DeshacerEvento -> {
            val t = try { if (Calendario.permisoEscribir(a)) Calendario.deshacer(a) else null } catch (_: Exception) { null }
            Hecho(if (t != null) "Hecho, he quitado «$t» del calendario." else "No encuentro nada reciente que quitar.")
        }
        is Ordenes.Orden.Alarma -> Hecho(
            "Listo, alarma a las ${o.hora}:${"%02d".format(o.minuto)} ⏰",
            Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, o.hora)
                .putExtra(AlarmClock.EXTRA_MINUTES, o.minuto).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        is Ordenes.Orden.Temporizador -> {
            val s = o.segundos
            val cuanto = when {
                s >= 3600 && s % 3600 == 0 -> "${s / 3600} ${if (s == 3600) "hora" else "horas"}"
                s >= 60 && s % 60 == 0 -> "${s / 60} ${if (s == 60) "minuto" else "minutos"}"
                else -> "$s segundos"
            }
            Hecho("Temporizador de $cuanto en marcha ⏱",
                Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        }
        is Ordenes.Orden.Color -> {
            Config.guardarColor(a, o.clave); EsferaWidget.refrescar(a)
            Hecho("Listo, ahora soy ${Config.COLORES.first { it.first == o.clave }.second.lowercase()}.")
        }
        is Ordenes.Orden.Estilo -> {
            Tema.guardar(a, o.clave)
            Hecho("Hecho, me pongo en estilo ${Tema.TODOS.first { it.clave == o.clave }.nombre}. Lo verás al volver a abrirme.")
        }
    }

    /** Abre lo que haga falta (en el hilo principal). Las alarmas y temporizadores no sacan de la app. */
    fun abrir(a: Activity, i: Intent) = try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
}
