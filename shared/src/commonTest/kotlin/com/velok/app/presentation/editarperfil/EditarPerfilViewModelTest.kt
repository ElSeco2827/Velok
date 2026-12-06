package com.velok.app.presentation.editarperfil

import com.velok.app.domain.model.MetaEntrenamiento
import com.velok.app.domain.model.PerfilFisico
import com.velok.app.domain.model.UnidadPeso
import com.velok.app.domain.model.Usuario
import com.velok.app.domain.model.librasAKg
import com.velok.app.domain.repository.UsuarioRepository
import com.velok.app.domain.usecase.GuardarPerfilFisicoUseCase
import com.velok.app.domain.usecase.ObtenerUsuarioUseCase
import com.velok.app.domain.validacion.ErrorCampo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class EditarPerfilViewModelTest {

    // 155.37 lb: en pantalla se ve redondeado ("155.4").
    private val perfil = PerfilFisico(LocalDate(2004, 4, 25), UnidadPeso.LB, 170, librasAKg(155.37), MetaEntrenamiento.MANTENER)

    private val usuarios = object : UsuarioRepository {
        val actual = MutableStateFlow<Usuario?>(Usuario("u", "Ana", "ana@velok.app", perfil = perfil))
        override fun observarUsuarioActual() = actual
        override suspend fun guardarPerfilFisico(perfil: PerfilFisico) = actual.update { it?.copy(perfil = perfil) }
    }
    private val guardado get() = usuarios.actual.value?.perfil

    private val reloj = object : Clock {
        override fun now() = Instant.parse("2026-12-06T18:00:00Z")
    }

    private fun crear() = EditarPerfilViewModel(ObtenerUsuarioUseCase(usuarios), GuardarPerfilFisicoUseCase(usuarios, reloj), reloj)

    @BeforeTest
    fun preparar() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun limpiar() = Dispatchers.resetMain()

    @Test
    fun abreConLosDatosGuardadosEnSuUnidad() {
        val estado = crear().estado.value
        assertEquals(perfil, estado.editado)
        assertEquals("170", estado.estaturaTexto)
        assertEquals("155.4", estado.pesoTexto)
    }

    @Test
    fun siNoSeTocaElPesoSeConservaExacto() {
        val vm = crear()
        vm.cambiarEstatura("172")
        vm.cambiarMeta(MetaEntrenamiento.GANAR_MUSCULO)
        vm.cambiarFecha(dia = 31, mes = 2, anio = 2004)
        var termino = false
        vm.guardar { termino = true }

        assertTrue(termino)
        assertEquals(
            perfil.copy(estaturaCm = 172, meta = MetaEntrenamiento.GANAR_MUSCULO, fechaNacimiento = LocalDate(2004, 2, 29)),
            guardado,
        )
    }

    @Test
    fun elPesoEscritoEnLibrasSeGuardaEnKg() {
        val vm = crear()
        vm.cambiarPeso("160,5")
        vm.guardar {}
        assertEquals(librasAKg(160.5), guardado?.pesoKg)
        assertEquals(UnidadPeso.LB, guardado?.unidadPeso)
    }

    @Test
    fun conErroresNoGuardaYSeBorranAlCorregir() {
        val vm = crear()
        vm.cambiarEstatura("99")
        vm.cambiarPeso("")
        vm.cambiarFecha(dia = 7, mes = 12, anio = 2008) // cumple 18 mañana
        var termino = false
        vm.guardar { termino = true }

        assertFalse(termino)
        assertEquals(perfil, guardado)
        val estado = vm.estado.value
        assertEquals(ErrorCampo.ESTATURA_FUERA_DE_RANGO, estado.errorEstatura)
        assertEquals(ErrorCampo.VACIO, estado.errorPeso)
        assertEquals(ErrorCampo.MENOR_DE_EDAD, estado.errorFecha)

        vm.cambiarEstatura("170")
        assertNull(vm.estado.value.errorEstatura)
    }
}
