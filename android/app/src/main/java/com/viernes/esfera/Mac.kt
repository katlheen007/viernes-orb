package com.viernes.esfera

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Habla con el servidor de Viernes que corre en el Mac. Llamar SIEMPRE fuera del hilo principal. */
object Mac {
    sealed class Resultado {
        data class Ok(val texto: String) : Resultado()
        data class Error(val texto: String) : Resultado()
    }

    private fun abrir(c: Context, ruta: String, metodo: String, timeoutLeer: Int): HttpURLConnection {
        val con = URL(Config.url(c) + ruta).openConnection() as HttpURLConnection
        con.requestMethod = metodo
        con.connectTimeout = 6000
        con.readTimeout = timeoutLeer
        con.setRequestProperty("Authorization", "Bearer " + Config.token(c))
        return con
    }

    val DORMIDA = "Tu ordenador no contesta, pero puedo ayudarte con otra cosa si quieres."

    fun preguntar(c: Context, texto: String): Resultado {
        if (!Config.listo(c)) return Resultado.Error("Todavía no me has configurado. Abre la app ${Config.N}.")
        val con: HttpURLConnection
        try {
            con = abrir(c, "/preguntar", "POST", 260_000)
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.connect() // si esto falla, la Mac no está (dormida, apagada o sin Tailscale)
        } catch (e: Exception) {
            return Resultado.Error(DORMIDA)
        }
        return try {
            con.outputStream.use { it.write(JSONObject().put("texto", texto).toString().toByteArray()) }
            when (con.responseCode) {
                200 -> Resultado.Ok(JSONObject(con.inputStream.bufferedReader().readText()).getString("respuesta"))
                401 -> Resultado.Error("Tu ordenador no reconoce la contraseña. Revisa los ajustes.")
                else -> Resultado.Error("Tu ordenador ha respondido raro. Prueba otra vez.")
            }
        } catch (e: java.net.SocketTimeoutException) {
            Resultado.Error("Tu ordenador está tardando demasiado. Prueba otra vez en un momento.")
        } catch (e: Exception) {
            Resultado.Error(DORMIDA)
        }
    }

    /** Un archivo de la carpeta VIERNES del Mac (ruta relativa); null si el Mac no está o no existe. */
    fun archivo(c: Context, ruta: String): ByteArray? = try {
        val con = abrir(c, "/archivo?ruta=" + java.net.URLEncoder.encode(ruta, "UTF-8"), "GET", 30_000)
        con.connectTimeout = 3000
        if (con.responseCode == 200) con.inputStream.use { it.readBytes() } else null
    } catch (e: Exception) { null }

    fun probar(c: Context): Boolean = try {
        abrir(c, "/estado", "GET", 6000).responseCode == 200
    } catch (e: Exception) { false }

    fun nuevaConversacion(c: Context) {
        try { abrir(c, "/nueva", "POST", 6000).apply { doOutput = true; outputStream.close() }.responseCode } catch (_: Exception) {}
    }
}
