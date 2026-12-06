package com.velok.app.presentation.editarperfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velok.app.domain.model.MetaEntrenamiento
import com.velok.app.domain.usecase.GuardarPerfilFisicoUseCase
import com.velok.app.domain.usecase.ObtenerUsuarioUseCase
import com.velok.app.domain.validacion.ReglasPerfil
import com.velok.app.presentation.util.fechaAjustada
import com.velok.app.presentation.util.formatearPeso
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** Edita los datos del cuestionario inicial desde Perfil, con sus mismas reglas. */
class EditarPerfilViewModel(
    obtenerUsuario: ObtenerUsuarioUseCase,
    private val guardarPerfil: GuardarPerfilFisicoUseCase,
    clock: Clock,
) : ViewModel() {

    private val _estado = MutableStateFlow(EditarPerfilUiState(hoy = clock.todayIn(TimeZone.currentSystemDefault())))
    val estado: StateFlow<EditarPerfilUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch {
            // Solo el primer valor: después manda lo que el usuario está escribiendo.
            val perfil = obtenerUsuario().mapNotNull { it?.perfil }.first()
            _estado.update {
                it.copy(
                    original = perfil,
                    editado = perfil,
                    estaturaTexto = perfil.estaturaCm.toString(),
                    pesoTexto = formatearPeso(perfil.pesoKg, perfil.unidadPeso),
                )
            }
        }
    }

    /** El día se ajusta si el mes elegido es más corto. */
    fun cambiarFecha(dia: Int, mes: Int, anio: Int) = _estado.update {
        it.copy(editado = it.editado?.copy(fechaNacimiento = fechaAjustada(anio, mes, dia)), errorFecha = null)
    }

    fun cambiarEstatura(texto: String) = _estado.update { it.copy(estaturaTexto = texto, errorEstatura = null) }
    fun cambiarPeso(texto: String) = _estado.update { it.copy(pesoTexto = texto, errorPeso = null) }
    fun cambiarMeta(meta: MetaEntrenamiento) = _estado.update { it.copy(editado = it.editado?.copy(meta = meta)) }

    fun guardar(onGuardado: () -> Unit) {
        val actual = _estado.value
        val editado = actual.editado ?: return
        if (actual.guardando) return
        val estatura = actual.estaturaTexto.toIntOrNull()
        val peso = actual.pesoKg
        val revisado = actual.copy(
            errorFecha = ReglasPerfil.validarFechaNacimiento(editado.fechaNacimiento, actual.hoy),
            errorEstatura = ReglasPerfil.validarEstatura(estatura),
            errorPeso = ReglasPerfil.validarPeso(peso),
        )
        val hayErrores = revisado.errorFecha != null || revisado.errorEstatura != null || revisado.errorPeso != null
        if (hayErrores || estatura == null || peso == null) {
            _estado.value = revisado
            return
        }
        _estado.value = revisado.copy(guardando = true)
        viewModelScope.launch {
            // El caso de uso vuelve a validar; aquí ya no debería haber errores.
            val error = guardarPerfil(editado.copy(estaturaCm = estatura, pesoKg = peso))
            _estado.update { it.copy(guardando = false, errorFecha = error) }
            if (error == null) onGuardado()
        }
    }
}
