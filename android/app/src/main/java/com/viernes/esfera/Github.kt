package com.viernes.esfera

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Acceso a la carpeta VIERNES en GitHub (repo privado) con un token que SOLO puede tocar ese repo.
 * Sirve para ver tus cosas y hablar con la Viernes de la nube aunque el Mac esté apagado.
 * Llamar SIEMPRE fuera del hilo principal.
 */
object Github {
    fun repo(c: Context) = Config.repo(c)

    fun listo(c: Context) = Config.github(c).isNotEmpty() && Config.repo(c).isNotEmpty()

    private fun ruta(r: String) = r.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun abrir(c: Context, camino: String, metodo: String = "GET", accept: String = "application/vnd.github+json"): HttpURLConnection {
        val con = URL("https://api.github.com/repos/${repo(c)}$camino").openConnection() as HttpURLConnection
        con.requestMethod = metodo
        con.connectTimeout = 10_000; con.readTimeout = 30_000
        con.setRequestProperty("Authorization", "Bearer " + Config.github(c))
        con.setRequestProperty("Accept", accept)
        con.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        return con
    }

    /** ¿El token funciona y llega al repo? */
    fun probar(c: Context): Boolean = try { abrir(c, "").responseCode == 200 } catch (_: Exception) { false }

    /** Todas las rutas de archivos de una rama (de una sola vez). null si no hay conexión. */
    fun arbol(c: Context, ref: String = "main"): List<String>? = try {
        val con = abrir(c, "/git/trees/${ruta(ref)}?recursive=1")
        if (con.responseCode != 200) null else {
            val arr = JSONObject(con.inputStream.bufferedReader().readText()).getJSONArray("tree")
            (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("type") == "blob" }.map { it.getString("path") }
        }
    } catch (_: Exception) { null }

    /** Contenido de un archivo; null si no existe (o no hay conexión). */
    fun leer(c: Context, archivo: String, ref: String = "main"): ByteArray? = try {
        val con = abrir(c, "/contents/${ruta(archivo)}?ref=${URLEncoder.encode(ref, "UTF-8")}", accept = "application/vnd.github.raw+json")
        con.readTimeout = 60_000
        if (con.responseCode != 200) null else con.inputStream.use { it.readBytes() }
    } catch (_: Exception) { null }

    /** Crea un archivo nuevo en main. */
    fun crear(c: Context, archivo: String, contenido: ByteArray, mensaje: String): Boolean = try {
        val con = abrir(c, "/contents/${ruta(archivo)}", "PUT")
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        val cuerpo = JSONObject()
            .put("message", mensaje)
            .put("content", android.util.Base64.encodeToString(contenido, android.util.Base64.NO_WRAP))
            .put("branch", "main")
        con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
        val ok = con.responseCode in 200..201
        if (!ok) android.util.Log.w("Viernes", "GitHub ${con.responseCode}: ${con.errorStream?.bufferedReader()?.readText()?.take(300)}")
        ok
    } catch (e: Exception) { android.util.Log.w("Viernes", "GitHub: $e"); false }
}
