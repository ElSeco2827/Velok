package com.velok.app.data.repository

import com.velok.app.data.local.BaseDatosVelok
import com.velok.app.data.local.SembradorDatos
import com.velok.app.data.local.aDominio
import com.velok.app.data.local.aFilas
import com.velok.app.domain.model.Plan
import com.velok.app.domain.repository.PlanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Planes de la cuenta con sesión iniciada, guardados en la base de datos local: sobreviven al
 * cerrar la app. Al cambiar de cuenta, los Flow emiten los planes de la nueva.
 */
class LocalPlanRepository(
    baseDatos: BaseDatosVelok,
    private val sembrador: SembradorDatos,
) : PlanRepository {

    private val dao = baseDatos.planDao()
    private val cuentaDao = baseDatos.cuentaDao()

    // Room vuelve a emitir cuando cambia cualquiera de las tablas del plan.
    override fun observarPlanes(): Flow<List<Plan>> = flow {
        sembrador.asegurarDatos()
        emitAll(dao.observarDeLaCuentaActual().map { planes -> planes.map { it.aDominio() } })
    }

    override fun observarPlan(id: String): Flow<Plan?> = flow {
        sembrador.asegurarDatos()
        emitAll(dao.observar(id).map { it?.aDominio() })
    }

    /**
     * Crea o actualiza. Un plan existente conserva su lugar en la lista; uno nuevo va al final.
     * Sin sesión iniciada, o si el plan es de otra cuenta, no guarda nada.
     */
    override suspend fun guardarPlan(plan: Plan) {
        sembrador.asegurarDatos()
        val cuentaId = cuentaDao.idActual() ?: return
        val existente = dao.porId(plan.id)
        if (existente != null && existente.cuentaId != cuentaId) return
        val orden = existente?.orden ?: (dao.ordenMaximo(cuentaId) + 1)
        val filas = plan.aFilas(orden, cuentaId)
        dao.reemplazar(filas.plan, filas.ejercicios, filas.series)
    }

    /** Borra el plan con sus ejercicios y series (cascada). El historial de sesiones se conserva. */
    override suspend fun eliminarPlan(id: String) {
        sembrador.asegurarDatos()
        dao.borrar(id)
    }
}
