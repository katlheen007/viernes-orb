package com.viernes.esfera

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Esfera animada, igual que la del Mac: índigo #383899 que se desvanece hacia el borde,
 * cambia un poco de tono según el estado y late con la voz.
 */
class OrbeView(c: Context) : View(c) {
    enum class Estado { REPOSO, ESCUCHANDO, PENSANDO, HABLANDO }

    var estado = Estado.REPOSO
    /** Volumen 0..1 (micrófono al escuchar). */
    var nivel = 0f
    /** Una de las claves de Config.COLORES. */
    var paleta = "verde"
    /** Fondo claro (Lino, Papel): la esfera se difumina hacia su propio color, sin bordes oscuros. */
    var claro = false

    private var t = 0f
    private var suave = 0f
    // color actual (se acerca poco a poco al del estado)
    private var cr = -1f; private var cg = 0f; private var cb = 0f
    private val cuerpo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { t += 1f / 60f; invalidate() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    /** En reposo y flotando, la esfera se queda quieta para no gastar batería. */
    fun dormir() { postDelayed({ if (estado == Estado.REPOSO) anim.pause() }, 1500) }
    fun despertar() { if (anim.isPaused) anim.resume() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    private fun argb(a: Float, r: Float, g: Float, b: Float) =
        Color.argb((a * 255).toInt(), r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))

    /** Para los colores nuevos: al escuchar se aclara, al pensar se apaga un poco y al hablar brilla algo más. */
    private fun tonos(c: Int): Triple<Float, Float, Float> {
        val r = Color.red(c).toFloat(); val g = Color.green(c).toFloat(); val b = Color.blue(c).toFloat()
        fun hacia(m: Float, k: Float) = Triple(r + (m - r) * k, g + (m - g) * k, b + (m - b) * k)
        return when (estado) {
            Estado.REPOSO -> Triple(r, g, b)
            Estado.ESCUCHANDO -> hacia(255f, 0.2f)
            Estado.PENSANDO -> Triple(r * 0.82f, g * 0.82f, b * 0.82f)
            Estado.HABLANDO -> hacia(255f, 0.1f)
        }
    }

    override fun onDraw(cv: Canvas) {
        val (tr, tg, tb) = when (paleta) {
            "blanco" -> when (estado) {
                Estado.REPOSO -> Triple(235f, 235f, 245f)
                Estado.ESCUCHANDO -> Triple(255f, 255f, 255f)
                Estado.PENSANDO -> Triple(220f, 215f, 245f)
                Estado.HABLANDO -> Triple(248f, 248f, 255f)
            }
            "indigo" -> when (estado) {
                Estado.REPOSO -> Triple(56f, 56f, 153f)
                Estado.ESCUCHANDO -> Triple(70f, 95f, 230f)
                Estado.PENSANDO -> Triple(110f, 70f, 210f)
                Estado.HABLANDO -> Triple(80f, 80f, 215f)
            }
            "verde" -> when (estado) { // verde clarito
                Estado.REPOSO -> Triple(125f, 214f, 160f)
                Estado.ESCUCHANDO -> Triple(150f, 235f, 180f)
                Estado.PENSANDO -> Triple(110f, 210f, 195f)
                Estado.HABLANDO -> Triple(140f, 228f, 172f)
            }
            else -> tonos(Config.COLORES.firstOrNull { it.first == paleta }?.third ?: Color.rgb(125, 214, 160))
        }
        if (cr < 0f) { cr = tr; cg = tg; cb = tb }
        cr += (tr - cr) * 0.08f; cg += (tg - cg) * 0.08f; cb += (tb - cb) * 0.08f

        val objetivo = when (estado) {
            Estado.REPOSO -> 0.035f * sin(t * 1.5f)
            Estado.ESCUCHANDO -> nivel * 0.45f + 0.02f * sin(t * 3f)
            Estado.PENSANDO -> 0.06f * sin(t * 4.5f)
            Estado.HABLANDO -> (0.5f + 0.5f * sin(t * 13f)) * 0.22f * (0.6f + 0.4f * sin(t * 3.1f))
        }
        suave += (objetivo - suave) * 0.22f
        val s = 1f + suave

        val cx = width / 2f; val cy = height / 2f
        val base = min(width, height) / 2f * 0.62f
        val r = base * s
        val rh = base * (s + maxOf(0f, suave) * 0.35f) * 1.45f

        halo.shader = RadialGradient(cx, cy, rh,
            intArrayOf(argb(if (claro) 0.22f else 0.35f, cr, cg, cb), argb(if (claro) 0.08f else 0.12f, cr, cg, cb), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, rh, halo)

        // al pensar, el centro de luz da vueltas
        val (ox, oy) = if (estado == Estado.PENSANDO) Pair(0.2f * r * cos(t * 3.5f), 0.2f * r * sin(t * 3.5f)) else Pair(0f, 0f)
        cuerpo.shader = RadialGradient(cx + ox, cy + oy, r,
            if (claro) intArrayOf(argb(1f, cr, cg, cb), argb(0.95f, cr, cg, cb), argb(0.45f, cr, cg, cb), Color.TRANSPARENT)
            else intArrayOf(argb(1f, cr, cg, cb), argb(0.85f, cr * 0.6f, cg * 0.6f, cb * 0.6f),
                argb(0.45f, cr * 0.25f, cg * 0.25f, cb * 0.3f), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 0.75f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, cuerpo)
    }
}
