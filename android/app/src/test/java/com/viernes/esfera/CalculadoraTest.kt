package com.viernes.esfera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculadoraTest {
    private fun r(d: String) = Calculadora.responder(d)

    @Test fun sumasYRestas() {
        assertEquals("Da 4.", r("cuánto es dos más dos"))
        assertEquals("Da 7.", r("¿Cuánto es 10 menos 3?"))
    }

    @Test fun multiplicarYDividir() {
        assertEquals("Da 45.", r("cuánto es 15 por 3"))
        assertEquals("Da 30.", r("calcula 120 entre 4"))
        assertEquals("Da 2,5.", r("cuánto es 5 dividido entre 2"))
        assertEquals("Da 14.", r("cuánto es 2 más 3 por 4"))
    }

    @Test fun porcentajesPotenciasYRaices() {
        assertEquals("Da 10.", r("cuánto es el 20 por ciento de 50"))
        assertEquals("Da 1024.", r("cuánto es 2 elevado a 10"))
        assertEquals("Da 9.", r("cuánto es la raíz cuadrada de 81"))
        assertEquals("Da 25.", r("cuánto es 5 al cuadrado"))
    }

    @Test fun decimales() {
        assertEquals("Da 4.", r("cuánto es 1,5 más 2,5"))
    }

    @Test fun errores() {
        assertEquals("Esa cuenta no me sale. ¿Me la dices de otra forma?", r("cuánto es 5 entre 0"))
        assertNull(r("cuánto es la vida"))
        assertNull(r("pon música"))
    }
}
