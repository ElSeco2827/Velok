package com.velok.app.presentation.editarperfil

import com.velok.app.domain.model.PerfilFisico
import com.velok.app.domain.model.pesoAKg
import com.velok.app.domain.validacion.ErrorCampo
import com.velok.app.presentation.util.formatearPeso
import com.velok.app.presentation.util.textoAPeso
import kotlinx.datetime.LocalDate

/**
 * @property original perfil guardado, tal como estaba al abrir la pantalla; null mientras carga.
 * @property editado lo que el usuario lleva cambiado (menos estatura y peso, que se escriben como
 *   texto y pueden estar incompletos).
 * @property pesoTexto en la unidad del usuario (kg o lb).
 */
data class EditarPerfilUiState(
    val hoy: LocalDate,
    val original: PerfilFisico? = null,
    val editado: PerfilFisico? = null,
    val estaturaTexto: String = "",
    val pesoTexto: String = "",
    val errorFecha: ErrorCampo? = null,
    val errorEstatura: ErrorCampo? = null,
    val errorPeso: ErrorCampo? = null,
    val guardando: Boolean = false,
) {
    /**
     * Peso escrito, en kg. Si no se tocó se devuelve el guardado: el texto está redondeado a un
     * decimal y guardarlo cambiaría el valor exacto. Null si lo escrito no es un número.
     */
    val pesoKg: Double?
        get() {
            val perfil = original ?: return null
            if (pesoTexto == formatearPeso(perfil.pesoKg, perfil.unidadPeso)) return perfil.pesoKg
            return textoAPeso(pesoTexto)?.let { pesoAKg(it, perfil.unidadPeso) }
        }
}
