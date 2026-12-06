package com.velok.app.presentation.editarperfil

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velok.app.domain.model.MetaEntrenamiento
import com.velok.app.domain.model.PerfilFisico
import com.velok.app.domain.model.UnidadPeso
import com.velok.app.domain.validacion.ErrorCampo
import com.velok.app.presentation.components.BotonVelok
import com.velok.app.presentation.components.CampoMedida
import com.velok.app.presentation.components.EstadoCargando
import com.velok.app.presentation.components.OpcionPildora
import com.velok.app.presentation.components.RuedaFecha
import com.velok.app.presentation.theme.VelokTheme
import com.velok.app.presentation.util.mensaje
import com.velok.app.presentation.util.nombre
import com.velok.app.presentation.util.sufijo
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import velok.shared.generated.resources.Res
import velok.shared.generated.resources.dato_estatura
import velok.shared.generated.resources.dato_meta
import velok.shared.generated.resources.dato_nacimiento
import velok.shared.generated.resources.dato_peso
import velok.shared.generated.resources.editar_datos_titulo
import velok.shared.generated.resources.ejemplo_estatura
import velok.shared.generated.resources.ejemplo_peso_kg
import velok.shared.generated.resources.ejemplo_peso_lb
import velok.shared.generated.resources.guardar_cambios
import velok.shared.generated.resources.sufijo_cm

/** Editar los datos del cuestionario (se abre desde Perfil): todos en una sola pantalla. */
@Composable
fun EditarPerfilScreen(
    onGuardado: () -> Unit,
    viewModel: EditarPerfilViewModel = koinViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    EditarPerfilContenido(
        estado = estado,
        acciones = AccionesEditarPerfil(
            onFecha = viewModel::cambiarFecha,
            onEstatura = viewModel::cambiarEstatura,
            onPeso = viewModel::cambiarPeso,
            onMeta = viewModel::cambiarMeta,
            onGuardar = { viewModel.guardar(onGuardado) },
        ),
    )
}

class AccionesEditarPerfil(
    val onFecha: (dia: Int, mes: Int, anio: Int) -> Unit = { _, _, _ -> },
    val onEstatura: (String) -> Unit = {},
    val onPeso: (String) -> Unit = {},
    val onMeta: (MetaEntrenamiento) -> Unit = {},
    val onGuardar: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditarPerfilContenido(
    estado: EditarPerfilUiState,
    acciones: AccionesEditarPerfil,
    modifier: Modifier = Modifier,
) {
    val perfil = estado.editado
    if (perfil == null) {
        EstadoCargando(modifier)
        return
    }
    val unidad = perfil.unidadPeso
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.editar_datos_titulo),
            style = VelokTheme.tipografia.headlineSmall,
            color = VelokTheme.colores.sobreFondo,
            modifier = Modifier.semantics { heading() },
        )
        Seccion(stringResource(Res.string.dato_nacimiento), estado.errorFecha, unidad) {
            RuedaFecha(perfil.fechaNacimiento, estado.hoy, acciones.onFecha)
        }
        Seccion(stringResource(Res.string.dato_estatura), estado.errorEstatura, unidad) {
            CampoMedida(
                valor = estado.estaturaTexto,
                onCambio = acciones.onEstatura,
                sufijo = stringResource(Res.string.sufijo_cm),
                placeholder = stringResource(Res.string.ejemplo_estatura),
                descripcion = stringResource(Res.string.dato_estatura),
            )
        }
        Seccion(stringResource(Res.string.dato_peso), estado.errorPeso, unidad) {
            CampoMedida(
                valor = estado.pesoTexto,
                onCambio = acciones.onPeso,
                sufijo = stringResource(unidad.sufijo),
                placeholder = stringResource(
                    if (unidad == UnidadPeso.KG) Res.string.ejemplo_peso_kg else Res.string.ejemplo_peso_lb,
                ),
                descripcion = stringResource(Res.string.dato_peso),
                decimal = true,
            )
        }
        Seccion(stringResource(Res.string.dato_meta), error = null, unidad) {
            FlowRow(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetaEntrenamiento.entries.forEach { meta ->
                    OpcionPildora(stringResource(meta.nombre), meta == perfil.meta, { acciones.onMeta(meta) })
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        BotonVelok(
            texto = stringResource(Res.string.guardar_cambios),
            onClick = acciones.onGuardar,
            cargando = estado.guardando,
        )
    }
}

/** Un dato: su nombre, el control para cambiarlo y, si lo hay, su error. */
@Composable
private fun Seccion(titulo: String, error: ErrorCampo?, unidad: UnidadPeso, contenido: @Composable () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Text(titulo, style = VelokTheme.tipografia.titleMedium, color = VelokTheme.colores.sobreFondoSecundario)
    Spacer(Modifier.height(8.dp))
    contenido()
    if (error != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = error.mensaje(unidad),
            style = VelokTheme.tipografia.bodySmall,
            color = VelokTheme.colores.alerta,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview
@Composable
private fun EditarPerfilContenidoPreview() {
    val perfil = PerfilFisico(LocalDate(2004, 4, 25), UnidadPeso.LB, 170, 100.0, MetaEntrenamiento.GANAR_MUSCULO)
    VelokTheme {
        Surface(color = VelokTheme.colores.fondo) {
            EditarPerfilContenido(
                EditarPerfilUiState(
                    hoy = LocalDate(2026, 12, 6),
                    original = perfil,
                    editado = perfil,
                    estaturaTexto = "99",
                    pesoTexto = "220.5",
                    errorEstatura = ErrorCampo.ESTATURA_FUERA_DE_RANGO,
                ),
                AccionesEditarPerfil(),
            )
        }
    }
}
