package com.viernes.esfera

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.EditText

/**
 * Los 4 estilos de la app (Grafito, Lino, Pizarra, Papel). Se elige arriba en Ajustes y se guarda.
 * Cada estilo define colores, si los títulos van con serifa y si los textos van dentro de una tarjeta.
 */
data class Tema(
    val clave: String,
    val nombre: String,
    val fondo: Int,          // fondo de la pantalla
    val tarjeta: Int,        // tarjetas y campos
    val borde: Int,
    val texto: Int,
    val suave: Int,          // textos secundarios (etiquetas, ayuda)
    val botonFondo: Int,     // botón principal
    val botonTexto: Int,
    val ok: Int,             // "Conectada"
    val error: Int,
    val claro: Boolean,      // fondo claro → la esfera se pinta sin bordes oscuros
    val serifa: Boolean,     // títulos con serifa
    val conTarjeta: Boolean, // la respuesta va dentro de una tarjeta
    val radio: Int,          // redondeo de campos y botones (dp)
) {
    companion object {
        val TODOS = listOf(
            Tema("grafito", "Grafito", Color.rgb(42, 42, 49), Color.rgb(51, 51, 59), Color.rgb(74, 74, 85),
                Color.rgb(242, 241, 246), Color.rgb(180, 178, 194), Color.rgb(242, 241, 246), Color.rgb(34, 34, 42),
                Color.rgb(143, 224, 174), Color.rgb(240, 130, 130), claro = false, serifa = false, conTarjeta = false, radio = 24),
            Tema("lino", "Lino", Color.rgb(243, 237, 227), Color.rgb(251, 248, 243), Color.rgb(221, 210, 194),
                Color.rgb(46, 41, 36), Color.rgb(107, 97, 88), Color.rgb(46, 41, 36), Color.rgb(243, 237, 227),
                Color.rgb(47, 122, 76), Color.rgb(176, 58, 46), claro = true, serifa = true, conTarjeta = true, radio = 14),
            Tema("pizarra", "Pizarra", Color.rgb(52, 58, 70), Color.rgb(42, 47, 57), Color.rgb(79, 87, 104),
                Color.rgb(238, 241, 245), Color.rgb(154, 164, 180), Color.rgb(238, 241, 245), Color.rgb(30, 34, 42),
                Color.rgb(143, 224, 174), Color.rgb(240, 130, 130), claro = false, serifa = false, conTarjeta = true, radio = 22),
            Tema("papel", "Papel", Color.rgb(251, 249, 245), Color.rgb(255, 255, 255), Color.rgb(226, 218, 206),
                Color.rgb(31, 28, 25), Color.rgb(110, 101, 92), Color.rgb(31, 28, 25), Color.rgb(251, 249, 245),
                Color.rgb(47, 122, 76), Color.rgb(176, 58, 46), claro = true, serifa = true, conTarjeta = false, radio = 24),
        )

        private const val PREFS = "viernes"
        fun actual(c: Context): Tema {
            val k = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tema", "grafito")
            return TODOS.firstOrNull { it.clave == k } ?: TODOS[0]
        }
        fun guardar(c: Context, clave: String) {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("tema", clave).apply()
        }
    }

    val titulo: Typeface get() = if (serifa) Typeface.create(Typeface.SERIF, Typeface.NORMAL) else Typeface.create("sans-serif-medium", Typeface.BOLD)

    private fun dp(c: Context, v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics)

    /** Rectángulo redondeado con borde opcional. */
    fun caja(c: Context, color: Int, radioDp: Int = radio, bordeColor: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(c, radioDp)
        bordeColor?.let { setStroke(dp(c, 1).toInt().coerceAtLeast(1), it) }
    }

    /** Botón principal (relleno) o secundario (con borde). */
    fun estilizar(b: Button, principal: Boolean) {
        val c = b.context
        val fondoBoton = if (principal) caja(c, botonFondo, 999) else caja(c, Color.TRANSPARENT, 999, borde)
        b.background = RippleDrawable(ColorStateList.valueOf(suave and 0x00FFFFFF or 0x33000000), fondoBoton, null)
        b.setTextColor(if (principal) botonTexto else texto)
        b.isAllCaps = false; b.textSize = 15f; b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        b.stateListAnimator = null
        b.minHeight = dp(c, 48).toInt()
        b.setPadding(dp(c, 20).toInt(), 0, dp(c, 20).toInt(), 0)
    }

    fun estilizar(e: EditText) {
        val c = e.context
        e.background = caja(c, tarjeta, radio.coerceAtMost(16), borde)
        e.setTextColor(texto); e.setHintTextColor(suave); e.textSize = 16f
        e.setPadding(dp(c, 16).toInt(), dp(c, 12).toInt(), dp(c, 16).toInt(), dp(c, 12).toInt())
    }

    /**
     * Android 15 dibuja la app por debajo del teclado y de la barra de gestos (adjustResize ya no basta):
     * deja hueco abajo para que lo que escribes siempre se vea encima del teclado.
     */
    fun teclado(a: android.app.Activity) {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        a.findViewById<View>(android.R.id.content).setOnApplyWindowInsetsListener { v, ins ->
            val abajo = ins.getInsets(android.view.WindowInsets.Type.ime() or android.view.WindowInsets.Type.navigationBars()).bottom
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, abajo)
            ins
        }
    }

    /** Barra de estado del color del fondo, con iconos oscuros si el fondo es claro. */
    fun barras(a: android.app.Activity) {
        a.window.statusBarColor = fondo
        a.window.navigationBarColor = fondo
        @Suppress("DEPRECATION")
        var f = a.window.decorView.systemUiVisibility
        f = if (claro) f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else f and (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
        @Suppress("DEPRECATION")
        a.window.decorView.systemUiVisibility = f
    }
}
