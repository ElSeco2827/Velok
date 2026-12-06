package com.velok.app.domain

import com.velok.app.domain.model.edadEn
import com.velok.app.domain.model.kgALibras
import com.velok.app.domain.model.librasAKg
import com.velok.app.domain.validacion.ErrorCampo
import com.velok.app.domain.validacion.ReglasPerfil
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReglasPerfilTest {

    private val hoy = LocalDate(2026, 11, 4)

    @Test
    fun edad_cuentaSoloCumpleanosPasados() {
        assertEquals(22, edadEn(LocalDate(2004, 4, 25), hoy))
        assertEquals(17, edadEn(LocalDate(2008, 11, 5), hoy))  // cumple 18 mañana
        assertEquals(18, edadEn(LocalDate(2008, 11, 4), hoy))  // cumple 18 hoy
    }

    @Test
    fun edad_cambiaElDiaDelCumpleanos() {
        val nacimiento = LocalDate(2004, 4, 25)
        assertEquals(21, edadEn(nacimiento, LocalDate(2026, 4, 24)))
        assertEquals(22, edadEn(nacimiento, LocalDate(2026, 4, 25)))
        // Cambio de año: el 31 de diciembre todavía no cumple; el 1 de enero sí.
        assertEquals(17, edadEn(LocalDate(2009, 1, 1), LocalDate(2026, 12, 31)))
        assertEquals(18, edadEn(LocalDate(2009, 1, 1), LocalDate(2027, 1, 1)))
        assertEquals(0, edadEn(hoy, hoy))
    }

    @Test
    fun edad_deQuienNacioEl29DeFebrero() {
        val nacimiento = LocalDate(2004, 2, 29)
        // En año no bisiesto cumple el 1 de marzo; en bisiesto, el 29 de febrero.
        assertEquals(21, edadEn(nacimiento, LocalDate(2026, 2, 28)))
        assertEquals(22, edadEn(nacimiento, LocalDate(2026, 3, 1)))
        assertEquals(23, edadEn(nacimiento, LocalDate(2028, 2, 28)))
        assertEquals(24, edadEn(nacimiento, LocalDate(2028, 2, 29)))
    }

    @Test
    fun fechaNacimiento_mayorDeEdadYNoFutura() {
        assertNull(ReglasPerfil.validarFechaNacimiento(LocalDate(2008, 11, 4), hoy))
        assertEquals(ErrorCampo.MENOR_DE_EDAD, ReglasPerfil.validarFechaNacimiento(LocalDate(2008, 11, 5), hoy))
        assertEquals(ErrorCampo.FECHA_FUTURA, ReglasPerfil.validarFechaNacimiento(LocalDate(2027, 1, 1), hoy))
    }

    @Test
    fun estatura_entre100y250() {
        assertEquals(ErrorCampo.VACIO, ReglasPerfil.validarEstatura(null))
        assertEquals(ErrorCampo.ESTATURA_FUERA_DE_RANGO, ReglasPerfil.validarEstatura(99))
        assertEquals(ErrorCampo.ESTATURA_FUERA_DE_RANGO, ReglasPerfil.validarEstatura(251))
        assertNull(ReglasPerfil.validarEstatura(170))
    }

    @Test
    fun peso_entre30y300Kg() {
        assertEquals(ErrorCampo.VACIO, ReglasPerfil.validarPeso(null))
        assertEquals(ErrorCampo.PESO_FUERA_DE_RANGO, ReglasPerfil.validarPeso(29.9))
        assertNull(ReglasPerfil.validarPeso(100.0))
    }

    @Test
    fun conversionLibras_idaYVuelta() {
        assertTrue(abs(librasAKg(220.0) - 99.79) < 0.01)
        assertTrue(abs(kgALibras(librasAKg(155.0)) - 155.0) < 1e-9)
        // 66 lb (≈ 29.9 kg) queda fuera del rango; 67 lb (≈ 30.4 kg) dentro.
        assertEquals(ErrorCampo.PESO_FUERA_DE_RANGO, ReglasPerfil.validarPeso(librasAKg(66.0)))
        assertNull(ReglasPerfil.validarPeso(librasAKg(67.0)))
    }
}
