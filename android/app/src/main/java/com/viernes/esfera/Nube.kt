package com.viernes.esfera

import android.content.Context
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.errors.RateLimitException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * «Modo sin Mac»: cuando el Mac no contesta, la esfera pregunta directamente a Claude por internet
 * con la clave de API guardada en Ajustes (se paga aparte, por uso). Llamar SIEMPRE fuera del hilo principal.
 */
object Nube {
    /** Modelo que contesta. Cambiar a "claude-haiku-5-5" si se quiere gastar mucho menos. */
    private const val MODELO = "claude-opus-5-5"

    /** Instrucciones de la asistente (las usa también Gemini). */
    val SISTEMA get() = """
        Eres ${Config.N}, la asistente personal de voz de esta persona, dentro de una esfera en su móvil Android.
        Contestas directamente desde el móvil (sin su ordenador).
        Habla en español, de tú, cercana, breve y con un toque de humor. Tu respuesta se lee en voz alta:
        una a tres frases, sin listas, sin markdown, sin emojis ni enlaces.
        No tienes internet en tiempo real ni acceso a sus archivos, recordatorios o calendario: si te pide algo
        de eso, dile con naturalidad que para eso hay que conectarte a su ordenador.
        Si quiere abrir una app del móvil, contesta SOLO con [[APP: nombre de la app]].
        Si quiere poner música o un vídeo en el YouTube del móvil, contesta SOLO con [[YOUTUBE: lo que hay que buscar]].
        Si quiere apuntar algo en su calendario, contesta SOLO con [[EVENTO: título | AAAA-MM-DD HH:MM | minutos]]
        (o [[EVENTO: título | AAAA-MM-DD]] si es de todo el día). Calcula la fecha a partir de hoy; si falta el día, pregúntaselo.
    """.trimIndent()

    private var cliente: AnthropicClient? = null
    private var claveCliente = ""

    /** Pequeña memoria de la conversación (se borra al cerrar la app): pares (pregunta, respuesta). */
    private val historial = ArrayDeque<Pair<String, String>>()

    fun lista(c: Context) = Config.claveClaude(c).isNotEmpty()
    fun olvidar() = historial.clear()

    private fun cliente(clave: String): AnthropicClient {
        if (cliente == null || clave != claveCliente) {
            cliente = AnthropicOkHttpClient.builder().apiKey(clave).maxRetries(1)
                .timeout(java.time.Duration.ofSeconds(40)).build()
            claveCliente = clave
        }
        return cliente!!
    }

    fun preguntar(c: Context, texto: String): Mac.Resultado {
        val clave = Config.claveClaude(c)
        if (clave.isEmpty()) return Mac.Resultado.Error(Mac.DORMIDA)
        val ahora = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale("es")).format(Date())
        val p = MessageCreateParams.builder()
            .model(MODELO)
            .maxTokens(1500L)
            .system("$SISTEMA\nAhora es $ahora.")
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
            // si el filtro de seguridad rechaza la pregunta, que la conteste otro modelo en vez de fallar
            .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
        historial.forEach { (pregunta, respuesta) -> p.addUserMessage(pregunta); p.addAssistantMessage(respuesta) }
        p.addUserMessage(texto)
        return try {
            val r = cliente(clave).messages().create(p.build())
            val stop = r.stopReason().orElse(null)
            if (stop == StopReason.REFUSAL) return Mac.Resultado.Ok("Uy, de eso prefiero no hablar. ¿Te ayudo con otra cosa?")
            val respuesta = r.content().mapNotNull { b -> b.text().orElse(null)?.text() }.joinToString(" ").trim()
            if (respuesta.isEmpty()) return Mac.Resultado.Error("Me he quedado en blanco. ¿Me lo repites?")
            historial.addLast(texto to respuesta)
            while (historial.size > 6) historial.removeFirst()
            Mac.Resultado.Ok(respuesta)
        } catch (e: UnauthorizedException) {
            Mac.Resultado.Error("La clave de Claude no funciona. Revísala en los ajustes.")
        } catch (e: RateLimitException) {
            Mac.Resultado.Error("Claude está saturado ahora mismo. Prueba en un momentito.")
        } catch (e: AnthropicServiceException) {
            android.util.Log.w("Viernes", "Claude API ${e.statusCode()}: ${e.message}")
            if (e.statusCode() == 400 && e.message?.contains("credit", true) == true)
                Mac.Resultado.Error("Se te ha acabado el saldo de la API de Claude.")
            else Mac.Resultado.Error("Claude ha respondido raro. Prueba otra vez.")
        } catch (e: Exception) {
            android.util.Log.w("Viernes", "Claude API: $e")
            Mac.Resultado.Error("Sin tu ordenador y sin internet no puedo contestarte eso.")
        }
    }
}
