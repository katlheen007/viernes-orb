package com.viernes.esfera

import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Busca en YouTube desde el propio móvil (sin el Mac) y devuelve el primer vídeo, o la búsqueda si no lo encuentra. */
object Youtube {
    fun primerVideo(busqueda: String): Uri? {
        val q = URLEncoder.encode(busqueda, "UTF-8")
        val busquedaUri = Uri.parse("https://www.youtube.com/results?search_query=$q")
        return try {
            val con = URL("https://www.youtube.com/results?search_query=$q").openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 10000
            con.setRequestProperty("User-Agent", "Mozilla/5.0")
            con.setRequestProperty("Accept-Language", "es-ES")
            val html = con.inputStream.bufferedReader().use { it.readText() }
            // el primer resultado de verdad (videoRenderer); los anuncios y shorts van en otros bloques
            val id = (Regex("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)
                ?: Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html))?.groupValues?.get(1)
            if (id != null) Uri.parse("https://www.youtube.com/watch?v=$id") else busquedaUri
        } catch (e: Exception) { null }
    }
}
