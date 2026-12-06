package com.velok.app.data.local

import com.velok.app.data.repository.DatosMock
import com.velok.app.domain.model.MetricaProgreso
import com.velok.app.domain.model.RangoTiempo
import com.velok.app.domain.model.iniciarSesion
import com.velok.app.domain.usecase.ObtenerComparacionMuscularUseCase
import com.velok.app.domain.usecase.ObtenerProgresoUseCase
import com.velok.app.domain.usecase.ObtenerResumenHorasUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Cada cuenta ve solo sus planes, su historial y sus estadísticas; el catálogo es compartido. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatosPorCuentaTest {

    private val repos = Repositorios(baseDatosEnMemoria())

    @After
    fun cerrar() = repos.cerrar()

    private suspend fun registrarAna() = repos.cuentas.registrar("Ana", CORREO_ANA, CONTRASENA_ANA)

    private val planDeAna = DatosMock.planes.first().copy(id = "plan-ana", nombre = "Plan de Ana")

    private fun sesionDeAna() = planDeAna.iniciarSesion("sesion-ana", relojFijo.now()).let { s ->
        s.copy(
            fin = relojFijo.now() + 30.minutes,
            ejercicios = s.ejercicios.map { e -> e.copy(series = e.series.map { it.copy(completada = true) }) },
        )
    }

    @Test
    fun unaCuentaNuevaEmpiezaVaciaPeroConElCatalogo() = runTest {
        registrarAna()
        assertEquals(emptyList(), repos.planes.observarPlanes().first())
        assertEquals(emptyList(), repos.sesiones.observarHistorial().first())
        assertEquals(DatosMock.ejercicios, repos.ejercicios.observarEjercicios().first())
    }

    @Test
    fun sinSesionIniciadaNoSeVeNiSeGuardaNada() = runTest {
        assertEquals(emptyList(), repos.planes.observarPlanes().first())
        repos.planes.guardarPlan(planDeAna)
        repos.sesiones.guardarSesion(sesionDeAna())

        repos.entrarConDemo()
        assertEquals(DatosMock.planes, repos.planes.observarPlanes().first())
        assertEquals(DatosMock.historial(relojFijo), repos.sesiones.observarHistorial().first())
    }

    @Test
    fun cadaCuentaVeSoloLoSuyo() = runTest {
        registrarAna()
        repos.planes.guardarPlan(planDeAna)
        val sesion = sesionDeAna()
        repos.sesiones.guardarSesion(sesion)
        assertEquals(listOf(planDeAna), repos.planes.observarPlanes().first())
        assertEquals(listOf(sesion), repos.sesiones.observarHistorial().first())

        repos.entrarConDemo()
        assertEquals(DatosMock.planes, repos.planes.observarPlanes().first())
        assertEquals(DatosMock.historial(relojFijo), repos.sesiones.observarHistorial().first())

        // Al volver, Ana encuentra lo suyo.
        repos.cuentas.ingresar(CORREO_ANA, CONTRASENA_ANA)
        assertEquals(listOf(planDeAna), repos.planes.observarPlanes().first())
        assertEquals(listOf(sesion), repos.sesiones.observarHistorial().first())
    }

    @Test
    fun noSePuedeVerEditarNiBorrarUnPlanDeOtraCuenta() = runTest {
        registrarAna()
        val ajeno = DatosMock.planes.first()
        assertNull(repos.planes.observarPlan(ajeno.id).first())
        repos.planes.guardarPlan(ajeno.copy(nombre = "Robado"))
        repos.planes.eliminarPlan(DatosMock.planes.last().id)
        assertEquals(emptyList(), repos.planes.observarPlanes().first())

        repos.entrarConDemo()
        assertEquals(DatosMock.planes, repos.planes.observarPlanes().first())
    }

    @Test
    fun losFlowSeActualizanAlCambiarDeCuenta() = runTest {
        repos.entrarConDemo()
        val planes = Emisiones(backgroundScope, repos.planes.observarPlanes())
        val historial = Emisiones(backgroundScope, repos.sesiones.observarHistorial())
        planes.esperar { it == DatosMock.planes }
        historial.esperar { it.isNotEmpty() }

        repos.cuentas.cerrarSesion()
        planes.esperar { it.isEmpty() }
        historial.esperar { it.isEmpty() }

        registrarAna()
        repos.planes.guardarPlan(planDeAna)
        planes.esperar { it == listOf(planDeAna) }

        repos.entrarConDemo()
        planes.esperar { it == DatosMock.planes }
        historial.esperar { it.isNotEmpty() }
    }

    @Test
    fun elProgresoYLasGraficasDelPerfilSonDeCadaCuenta() = runTest {
        val progreso = ObtenerProgresoUseCase(repos.sesiones, relojFijo)
        val horas = ObtenerResumenHorasUseCase(repos.sesiones, relojFijo)
        val musculos = ObtenerComparacionMuscularUseCase(repos.sesiones, relojFijo)

        repos.entrarConDemo()
        val puntosDemo = progreso(null, MetricaProgreso.VOLUMEN, RangoTiempo.TRES_MESES).first()
        assertTrue(horas(RangoTiempo.TRES_MESES).first().semanas.sumOf { it.horas } > 0)
        assertTrue(musculos(RangoTiempo.TRES_MESES).first().actual.values.sum() > 0)

        registrarAna()
        assertNotEquals(puntosDemo, progreso(null, MetricaProgreso.VOLUMEN, RangoTiempo.TRES_MESES).first())
        assertEquals(0.0, horas(RangoTiempo.TRES_MESES).first().semanas.sumOf { it.horas })
        assertEquals(0, musculos(RangoTiempo.TRES_MESES).first().actual.values.sum())
    }

    private companion object {
        const val CORREO_ANA = "ana@velok.app"
        const val CONTRASENA_ANA = "secreta123"
    }
}
