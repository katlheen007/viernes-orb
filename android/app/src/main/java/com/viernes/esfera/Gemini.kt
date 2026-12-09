package com.viernes.esfera

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pensar con Gemini desde el móvil, con una clave gratis de Google AI Studio (aistudio.google.com/apikey).
 * Usa el modelo «gemini-flash-latest» (Google lo actualiza solo). Llamar SIEMPRE fuera del hilo principal.
 */
object Gemini {
    private const val MODELO = "gemini-flash-latest"
    private const val URL_API = "https://generativelanguage.googleapis.com/v1beta/models/$MODELO:generateContent"

    /** Pequeña memoria de la conversación (se borra al cerrar la app). */
    private val historial = ArrayDeque<Pair<String, String>>()

    fun lista(c: Context) = Config.claveGemini(c).isNotEmpty()
    fun olvidar() = historial.clear()

    private fun turno(rol: String, texto: String) = JSONObject()
        .put("role", rol).put("parts", JSONArray().put(JSONObject().put("text", texto)))

    fun preguntar(c: Context, texto: String): Mac.Resultado {
        val clave = Config.claveGemini(c)
        if (clave.isEmpty()) return Mac.Resultado.Error(Mac.DORMIDA)
        val ahora = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale("es")).format(Date())
        val contenidos = JSONArray()
        historial.forEach { (p, r) -> contenidos.put(turno("user", p)); contenidos.put(turno("model", r)) }
        contenidos.put(turno("user", texto))
        val cuerpo = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "${Nube.SISTEMA}\nAhora es $ahora."))))
            .put("contents", contenidos)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 1024))
        return try {
            val con = URL(URL_API).openConnection() as HttpURLConnection
            con.requestMethod = "POST"; con.doOutput = true
            con.connectTimeout = 10000; con.readTimeout = 40000
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.setRequestProperty("x-goog-api-key", clave)
            con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            val codigo = con.responseCode
            val texto2 = (if (codigo in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.readText() ?: ""
            when {
                codigo == 400 && texto2.contains("API_KEY", true) || codigo == 401 || codigo == 403 ->
                    Mac.Resultado.Error("La clave de Gemini no funciona. Revísala en los ajustes.")
                codigo == 429 -> Mac.Resultado.Error("He llegado al límite gratis de Gemini por ahora. Prueba en un rato.")
                codigo !in 200..299 -> Mac.Resultado.Error("Gemini no contesta ahora mismo. Prueba otra vez.")
                else -> {
                    val partes = JSONObject(texto2).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")
                    val respuesta = (0 until (partes?.length() ?: 0))
                        .mapNotNull { partes!!.optJSONObject(it)?.optString("text")?.takeIf { t -> t.isNotBlank() } }
                        .joinToString(" ").trim()
                    if (respuesta.isEmpty()) Mac.Resultado.Ok("Uy, de eso prefiero no hablar. ¿Te ayudo con otra cosa?")
                    else {
                        historial.addLast(texto to respuesta)
                        while (historial.size > 6) historial.removeFirst()
                        Mac.Resultado.Ok(respuesta)
                    }
                }
            }
        } catch (_: java.io.IOException) {
            Mac.Resultado.Error("No consigo llegar a Gemini. ¿Tienes internet?")
        }
    }
}
