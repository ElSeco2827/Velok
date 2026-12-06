package com.velok.app.data.repository

import com.velok.app.data.local.BaseDatosVelok
import com.velok.app.data.local.SembradorDatos
import com.velok.app.data.local.aDominio
import com.velok.app.data.local.aFilas
import com.velok.app.domain.model.SesionEntrenamiento
import com.velok.app.domain.repository.SesionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Historial de la cuenta con sesión iniciada, guardado en la base de datos local, del entrenamiento
 * más antiguo al más reciente.
 */
class LocalSesionRepository(
    baseDatos: BaseDatosVelok,
    private val sembrador: SembradorDatos,
) : SesionRepository {

    private val dao = baseDatos.sesionDao()
    private val cuentaDao = baseDatos.cuentaDao()

    override fun observarHistorial(): Flow<List<SesionEntrenamiento>> = flow {
        sembrador.asegurarDatos()
        emitAll(dao.observarDeLaCuentaActual().map { sesiones -> sesiones.map { it.aDominio() } })
    }

    /** La sesión queda en el historial de la cuenta actual; sin sesión iniciada no se guarda. */
    override suspend fun guardarSesion(sesion: SesionEntrenamiento) {
        sembrador.asegurarDatos()
        val cuentaId = cuentaDao.idActual() ?: return
        val filas = sesion.aFilas(cuentaId)
        dao.guardar(filas.sesion, filas.ejercicios, filas.series)
    }
}
