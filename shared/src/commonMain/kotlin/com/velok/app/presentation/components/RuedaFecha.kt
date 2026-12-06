package com.velok.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.velok.app.presentation.theme.VelokTheme
import com.velok.app.presentation.util.diasEnMes
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import velok.shared.generated.resources.Res
import velok.shared.generated.resources.meses
import velok.shared.generated.resources.pregunta_nacimiento

/** Años que ofrece la rueda, contando hacia atrás desde hoy. */
private const val ANIOS_EN_RUEDA = 100

/** Fecha de nacimiento con tres ruedas: día, mes y año. */
@Composable
fun RuedaFecha(
    fecha: LocalDate,
    hoy: LocalDate,
    onFecha: (dia: Int, mes: Int, anio: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val meses = stringArrayResource(Res.array.meses)
    val anios = ((hoy.year - ANIOS_EN_RUEDA)..hoy.year).toList()
    val dias = (1..diasEnMes(fecha.year, fecha.month.ordinal + 1)).toList()
    val mes = fecha.month.ordinal + 1

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SelectorRueda(
            opciones = dias.map { it.toString() },
            seleccionado = fecha.day - 1,
            onSeleccion = { i -> onFecha(dias[i], mes, fecha.year) },
            descripcion = stringResource(Res.string.pregunta_nacimiento),
            modifier = Modifier.width(36.dp),
        )
        SelectorRueda(
            opciones = meses,
            seleccionado = mes - 1,
            onSeleccion = { i -> onFecha(fecha.day, i + 1, fecha.year) },
            descripcion = meses[mes - 1],
            modifier = Modifier.width(110.dp),
        )
        SelectorRueda(
            opciones = anios.map { it.toString() },
            seleccionado = anios.indexOf(fecha.year).coerceAtLeast(0),
            onSeleccion = { i -> onFecha(fecha.day, mes, anios[i]) },
            descripcion = fecha.year.toString(),
            modifier = Modifier.width(56.dp),
        )
    }
}

@Preview
@Composable
private fun RuedaFechaPreview() {
    VelokTheme {
        Surface(color = VelokTheme.colores.fondo) {
            RuedaFecha(LocalDate(2004, 4, 25), LocalDate(2026, 12, 6), { _, _, _ -> })
        }
    }
}
