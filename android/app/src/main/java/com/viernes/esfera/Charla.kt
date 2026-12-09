package com.viernes.esfera

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * La conversación con Viernes (lo escrito y lo hablado con la esfera), guardada en el móvil.
 * La pantalla de escribir la muestra; los documentos que salen aquí aparecen en «Recientes».
 */
object Charla {
    data class Mensaje(
        val id: String,
        val deMi: Boolean,
        val texto: String,
        val docs: List<Etiquetas.Doc> = emptyList(),
        val fecha: Long = System.currentTimeMillis(),
        val esperando: Boolean = false, // pregunta mandada a la Viernes de la nube, sin respuesta aún
    )

    private const val MAX = 300
    private val oyentes = mutableSetOf<() -> Unit>()
    private var cache: MutableList<Mensaje>? = null

    private fun archivo(c: Context) = File(c.filesDir, "charla.json")

    @Synchronized
    private fun cargar(c: Context): MutableList<Mensaje> {
        cache?.let { return it }
        val l = mutableListOf<Mensaje>()
        try {
            val arr = JSONArray(archivo(c).readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val d = o.optJSONArray("docs") ?: JSONArray()
                l += Mensaje(o.getString("id"), o.getBoolean("yo"), o.getString("texto"),
                    (0 until d.length()).map { d.getJSONObject(it).let { x -> Etiquetas.Doc(x.getString("ruta"), x.optString("ref", "main")) } },
                    o.optLong("fecha"), o.optBoolean("esperando"))
            }
        } catch (_: Exception) { }
        cache = l
        return l
    }

    @Synchronized
    private fun guardar(c: Context) {
        val l = cargar(c)
        while (l.size > MAX) l.removeAt(0)
        val arr = JSONArray()
        l.forEach { m ->
            arr.put(JSONObject().put("id", m.id).put("yo", m.deMi).put("texto", m.texto).put("fecha", m.fecha)
                .put("esperando", m.esperando)
                .put("docs", JSONArray().apply { m.docs.forEach { put(JSONObject().put("ruta", it.ruta).put("ref", it.ref)) } }))
        }
        archivo(c).writeText(arr.toString())
    }

    private fun avisar() { val l = synchronized(oyentes) { oyentes.toList() }; l.forEach { it() } }

    fun escuchar(f: () -> Unit) = synchronized(oyentes) { oyentes += f }
    fun dejar(f: () -> Unit) = synchronized(oyentes) { oyentes -= f }

    @Synchronized fun todos(c: Context): List<Mensaje> = cargar(c).toList()

    fun agregar(c: Context, m: Mensaje) {
        synchronized(this) { cargar(c) += m; guardar(c) }
        avisar()
    }

    fun nuevoId() = "m" + System.currentTimeMillis() + (100..999).random()

    private fun marcar(c: Context, id: String, valor: Boolean) {
        synchronized(this) {
            val l = cargar(c)
            val i = l.indexOfFirst { it.id == id }
            if (i >= 0) l[i] = l[i].copy(esperando = valor)
            guardar(c)
        }
        avisar()
    }

    /** La pregunta `id` se mandó a la Viernes de la nube y aún no tiene respuesta. */
    fun esperando(c: Context, id: String) = marcar(c, id, true)

    /** Ya llegó la respuesta de la nube a la pregunta `id`. */
    fun respondida(c: Context, id: String) = marcar(c, id, false)

    /** Los últimos intercambios (para que la Viernes de la nube sepa de qué hablábamos). */
    fun historial(c: Context, n: Int = 8): List<Mensaje> = todos(c).filter { !it.esperando }.takeLast(n)

    /** Documentos que han salido en la conversación, del más nuevo al más viejo (sin repetir). */
    fun documentos(c: Context): List<Etiquetas.Doc> = todos(c).reversed().flatMap { it.docs }.distinctBy { it.ruta }

    fun borrarTodo(c: Context) {
        synchronized(this) { cargar(c).clear(); guardar(c) }
        avisar()
    }
}
