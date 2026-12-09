package com.viernes.esfera

import java.text.Normalizer
import kotlin.math.pow

/**
 * Calculadora hablada, sin internet: «cuánto es 15 por 3», «calcula 120 entre 4», «el 20 por ciento de 50»,
 * «raíz de 81», «2 elevado a 10». Solo Kotlin puro (se prueba en CalculadoraTest).
 */
object Calculadora {
    private val PALABRAS = mapOf(
        "cero" to "0", "un" to "1", "uno" to "1", "una" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4", "cinco" to "5",
        "seis" to "6", "siete" to "7", "ocho" to "8", "nueve" to "9", "diez" to "10", "once" to "11", "doce" to "12",
        "trece" to "13", "catorce" to "14", "quince" to "15", "veinte" to "20", "treinta" to "30", "cuarenta" to "40",
        "cincuenta" to "50", "cien" to "100", "ciento" to "100", "mil" to "1000",
    )

    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("[¿?¡!]"), "").trim()

    /** Si la frase es una cuenta, devuelve la expresión ya en símbolos ("15*3"); si no, null. */
    fun expresion(dicho: String): String? {
        var t = normal(dicho)
        val m = Regex("^(?:oye \\S+ )?(cuanto es|cuanto son|cuanto da|calcula|calculame|resuelve|haz la cuenta)\\s+(.+)$").find(t) ?: return null
        t = m.groupValues[2].removeSuffix(".").trim()
        t = t.replace(Regex("\\b(el|la|los|las)\\b"), " ")
        t = t.replace(Regex("(\\d+(?:[.,]\\d+)?|\\w+) por ciento de (\\d+(?:[.,]\\d+)?|\\w+)"), "($1/100*$2)")
        t = t.replace(Regex("\\b(?:raiz cuadrada|raiz) de (\\d+(?:[.,]\\d+)?)"), "r$1")
        t = t.replace(Regex("\\b(multiplicado por|por|x)\\b"), "*")
            .replace(Regex("\\b(dividido entre|dividido por|dividido|entre)\\b"), "/")
            .replace(Regex("\\b(elevado a la|elevado al|elevado a|a la potencia de)\\b"), "^")
            .replace(Regex("\\bal cuadrado\\b"), "^2").replace(Regex("\\bal cubo\\b"), "^3")
            .replace(Regex("\\bmas\\b"), "+").replace(Regex("\\bmenos\\b"), "-")
            .replace(Regex("(\\d),(\\d)"), "$1.$2").replace(Regex("\\bcoma\\b"), ".")
        t = Regex("\\b[a-z]+\\b").replace(t) { w -> PALABRAS[w.value] ?: w.value }
        t = t.replace(Regex("\\s+"), "")
        if (!Regex("^[0-9.+\\-*/^()r]+$").matches(t) || !Regex("\\d").containsMatchIn(t)) return null
        return t
    }

    /** Calcula una expresión en símbolos. null si no se puede (dividir entre cero, mal escrita…). */
    fun calcular(expr: String): Double? = try {
        val p = Parser(expr); val v = p.suma()
        if (p.i != expr.length || v.isNaN() || v.isInfinite()) null else v
    } catch (_: Exception) { null }

    /** 3.5 → "3,5"; 4.0 → "4"; redondeado a 4 decimales. */
    fun bonito(v: Double): String {
        val r = Math.round(v * 10000.0) / 10000.0
        return if (r == Math.floor(r) && kotlin.math.abs(r) < 1e15) r.toLong().toString() else r.toString().replace('.', ',')
    }

    /** Frase completa → respuesta hablada, o null si no es una cuenta. */
    fun responder(dicho: String): String? {
        val e = expresion(dicho) ?: return null
        val v = calcular(e) ?: return "Esa cuenta no me sale. ¿Me la dices de otra forma?"
        return "Da ${bonito(v)}."
    }

    private class Parser(val s: String) {
        var i = 0
        private fun ver() = if (i < s.length) s[i] else ' '
        fun suma(): Double {
            var v = producto()
            while (ver() == '+' || ver() == '-') { val o = s[i++]; val w = producto(); v = if (o == '+') v + w else v - w }
            return v
        }
        private fun producto(): Double {
            var v = potencia()
            while (ver() == '*' || ver() == '/') {
                val o = s[i++]; val w = potencia()
                v = if (o == '*') v * w else { if (w == 0.0) throw ArithmeticException(); v / w }
            }
            return v
        }
        private fun potencia(): Double {
            val b = unario()
            return if (ver() == '^') { i++; b.pow(potencia()) } else b
        }
        private fun unario(): Double = when (ver()) {
            '-' -> { i++; -unario() }
            '+' -> { i++; unario() }
            'r' -> { i++; kotlin.math.sqrt(unario()) }
            '(' -> { i++; val v = suma(); if (ver() != ')') throw IllegalArgumentException(); i++; v }
            else -> {
                val ini = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                if (ini == i) throw IllegalArgumentException()
                s.substring(ini, i).toDouble()
            }
        }
    }
}
