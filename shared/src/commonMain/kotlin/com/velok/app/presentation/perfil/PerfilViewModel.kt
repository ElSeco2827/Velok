package com.velok.app.presentation.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velok.app.domain.model.RangoTiempo
import com.velok.app.domain.model.UnidadPeso
import com.velok.app.domain.model.edadEn
import com.velok.app.domain.usecase.CambiarUnidadPesoUseCase
import com.velok.app.domain.usecase.CerrarSesionUseCase
import com.velok.app.domain.usecase.ObtenerComparacionMuscularUseCase
import com.velok.app.domain.usecase.ObtenerResumenHorasUseCase
import com.velok.app.domain.usecase.ObtenerUsuarioUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** Perfil: saludo, datos del cuestionario, horas por semana y series por grupo muscular. */
@OptIn(ExperimentalCoroutinesApi::class)
class PerfilViewModel(
    obtenerUsuario: ObtenerUsuarioUseCase,
    obtenerResumenHoras: ObtenerResumenHorasUseCase,
    obtenerComparacionMuscular: ObtenerComparacionMuscularUseCase,
    private val cerrarSesion: CerrarSesionUseCase,
    private val cambiarUnidadPeso: CambiarUnidadPesoUseCase,
    clock: Clock,
) : ViewModel() {

    private val _estado = MutableStateFlow(PerfilUiState())
    val estado: StateFlow<PerfilUiState> = _estado.asStateFlow()

    init {
        // Usuario con sesión iniciada (el que entró por la pantalla de inicio de sesión).
        obtenerUsuario()
            .onEach { usuario ->
                val hoy = clock.todayIn(TimeZone.currentSystemDefault())
                val edad = usuario?.perfil?.let { edadEn(it.fechaNacimiento, hoy) }
                _estado.update { it.copy(cargando = false, usuario = usuario, edad = edad) }
            }
            .launchIn(viewModelScope)
        _estado
            .map { it.rango }
            .distinctUntilChanged()
            .flatMapLatest { rango -> combine(obtenerResumenHoras(rango), obtenerComparacionMuscular(rango)) { h, m -> h to m } }
            .onEach { (horas, musculos) -> _estado.update { it.copy(horas = horas, musculos = musculos) } }
            .launchIn(viewModelScope)
    }

    fun cambiarRango(rango: RangoTiempo) = _estado.update { it.copy(rango = rango) }

    /**
     * Se guarda en la base de datos; como el usuario se observa, este perfil y las demás pantallas
     * reciben la nueva unidad al instante.
     */
    fun cambiarUnidad(unidad: UnidadPeso) {
        viewModelScope.launch { cambiarUnidadPeso(unidad) }
    }

    /** Cierra la sesión y avisa a la pantalla cuando terminó, para que navegue al inicio. */
    fun cerrarSesion(alTerminar: () -> Unit) {
        viewModelScope.launch {
            cerrarSesion()
            alTerminar()
        }
    }

    companion object {
        /** Periodos que ofrece el selector del perfil. */
        val rangos = listOf(RangoTiempo.MES, RangoTiempo.TRES_MESES)
    }
}
