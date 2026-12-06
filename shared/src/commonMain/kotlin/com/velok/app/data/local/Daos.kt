package com.velok.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Consultas de cada tabla. Las que devuelven Flow vuelven a emitir solas cuando cambian las tablas
// que leen: así las pantallas se actualizan sin recargar.

@Dao
interface EjercicioDao {
    @Query("SELECT * FROM ejercicio ORDER BY orden")
    suspend fun todos(): List<EjercicioEntidad>

    @Query("SELECT * FROM ejercicio WHERE id = :id")
    suspend fun porId(id: String): EjercicioEntidad?

    @Query("SELECT COUNT(*) FROM ejercicio")
    suspend fun contar(): Int

    /**
     * Lo que se muestra en el catálogo: los de ExerciseDB si ya hay alguno descargado; si no, los
     * de ejemplo. Los de ejemplo siguen en la tabla para los planes y el historial que los usan.
     */
    @Query(
        """
        SELECT * FROM ejercicio
        WHERE origen = CASE WHEN EXISTS (SELECT 1 FROM ejercicio WHERE origen = 'EXERCISEDB')
                            THEN 'EXERCISEDB' ELSE 'EJEMPLO' END
        ORDER BY orden, nombre COLLATE NOCASE
        """,
    )
    fun observarCatalogo(): Flow<List<EjercicioEntidad>>

    /**
     * Búsqueda en el catálogo visible (mismas reglas que [observarCatalogo]), hecha en SQLite para
     * no filtrar en memoria los 1,500 ejercicios.
     *
     * @param texto ya normalizado y con `%`, `_` y `\` escapados (ver [patronLike]); vacío = sin
     *   búsqueda. Coincide con el nombre o, si se pasan, con músculos y categorías en español.
     * @param equipo nombre de un TipoEquipo, o null para cualquiera.
     * @param categoria nombre de un TipoCategoria, o null para cualquiera.
     */
    @Query(
        """
        SELECT * FROM ejercicio
        WHERE origen = CASE WHEN EXISTS (SELECT 1 FROM ejercicio WHERE origen = 'EXERCISEDB')
                            THEN 'EXERCISEDB' ELSE 'EJEMPLO' END
          AND (:equipo IS NULL OR equipo = :equipo)
          AND (:categoria IS NULL OR categoria = :categoria)
          AND (:texto = ''
               OR nombreBusqueda LIKE '%' || :texto || '%' ESCAPE '\'
               OR musculoPrimario IN (:musculos)
               OR categoria IN (:categorias))
        ORDER BY orden, nombre COLLATE NOCASE
        """,
    )
    fun buscar(
        texto: String,
        musculos: List<String>,
        categorias: List<String>,
        equipo: String?,
        categoria: String?,
    ): Flow<List<EjercicioEntidad>>

    @Query("SELECT COUNT(*) FROM ejercicio WHERE origen = 'EXERCISEDB'")
    fun observarCantidadDescargados(): Flow<Int>

    /**
     * Guarda ejercicios descargados. Upsert (y no REPLACE) a propósito: REPLACE borra la fila
     * antes de insertarla y rompería las llaves foráneas de los planes que ya la usan.
     */
    @Upsert
    suspend fun guardar(ejercicios: List<EjercicioEntidad>)
}

/**
 * Prepara un texto ya normalizado para `LIKE ... ESCAPE '\'`: lo que escribe el usuario se busca
 * literal ("100%" no debe funcionar como comodín).
 */
fun patronLike(texto: String): String =
    texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

@Dao
interface SincronizacionDao {
    @Query("SELECT * FROM sincronizacion_catalogo WHERE clave = 0")
    suspend fun obtener(): SincronizacionCatalogoEntidad?

    @Upsert
    suspend fun guardar(estado: SincronizacionCatalogoEntidad)
}

/**
 * Los planes y las sesiones se leen siempre filtrados por la cuenta con sesión iniciada. Como las
 * consultas leen la tabla usuario_actual, sus Flow vuelven a emitir al cerrar sesión o entrar otra
 * cuenta. Sin sesión, la subconsulta es NULL y no hay resultados.
 */
private const val ID_CUENTA_ACTUAL = "(SELECT usuarioId FROM usuario_actual WHERE clave = 0)"

@Dao
abstract class PlanDao {
    @Transaction
    @Query("SELECT * FROM plan WHERE cuentaId = $ID_CUENTA_ACTUAL ORDER BY orden")
    abstract fun observarDeLaCuentaActual(): Flow<List<PlanCompleto>>

    @Transaction
    @Query("SELECT * FROM plan WHERE id = :id AND cuentaId = $ID_CUENTA_ACTUAL")
    abstract fun observar(id: String): Flow<PlanCompleto?>

    @Query("SELECT * FROM plan WHERE id = :id")
    abstract suspend fun porId(id: String): PlanEntidad?

    @Query("SELECT COALESCE(MAX(orden), -1) FROM plan WHERE cuentaId = :cuentaId")
    abstract suspend fun ordenMaximo(cuentaId: String): Int

    @Query("SELECT COUNT(*) FROM plan")
    abstract suspend fun contar(): Int

    @Query("DELETE FROM plan WHERE id = :id AND cuentaId = $ID_CUENTA_ACTUAL")
    abstract suspend fun borrar(id: String)

    @Upsert
    protected abstract suspend fun guardarPlan(plan: PlanEntidad)

    @Query("DELETE FROM plan_ejercicio WHERE planId = :planId")
    protected abstract suspend fun borrarEjercicios(planId: String)

    @Insert
    protected abstract suspend fun insertarEjercicios(ejercicios: List<PlanEjercicioEntidad>)

    @Insert
    protected abstract suspend fun insertarSeries(series: List<SeriePlanEntidad>)

    /**
     * Guarda el plan completo en una transacción: actualiza la fila del plan y reemplaza sus
     * ejercicios y series (borrar los ejercicios borra también sus series, por la cascada).
     */
    @Transaction
    open suspend fun reemplazar(plan: PlanEntidad, ejercicios: List<PlanEjercicioEntidad>, series: List<SeriePlanEntidad>) {
        guardarPlan(plan)
        borrarEjercicios(plan.id)
        insertarEjercicios(ejercicios)
        insertarSeries(series)
    }
}

@Dao
abstract class SesionDao {
    @Transaction
    @Query("SELECT * FROM sesion WHERE cuentaId = $ID_CUENTA_ACTUAL ORDER BY inicioMs")
    abstract fun observarDeLaCuentaActual(): Flow<List<SesionCompleta>>

    @Query("SELECT COUNT(*) FROM sesion")
    abstract suspend fun contar(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertarSesion(sesion: SesionEntidad)

    @Insert
    protected abstract suspend fun insertarEjercicios(ejercicios: List<SesionEjercicioEntidad>)

    @Insert
    protected abstract suspend fun insertarSeries(series: List<SerieSesionEntidad>)

    @Query("DELETE FROM sesion_ejercicio WHERE sesionId = :sesionId")
    protected abstract suspend fun borrarEjercicios(sesionId: String)

    /** Guarda la sesión con sus ejercicios y series en una transacción. */
    @Transaction
    open suspend fun guardar(sesion: SesionEntidad, ejercicios: List<SesionEjercicioEntidad>, series: List<SerieSesionEntidad>) {
        insertarSesion(sesion)
        borrarEjercicios(sesion.id)
        insertarEjercicios(ejercicios)
        insertarSeries(series)
    }
}

@Dao
interface CuentaDao {
    @Query("SELECT * FROM cuenta WHERE correo = :correo")
    suspend fun porCorreo(correo: String): CuentaEntidad?

    @Query("SELECT * FROM cuenta WHERE id = :id")
    suspend fun porId(id: String): CuentaEntidad?

    @Query("SELECT COUNT(*) FROM cuenta")
    suspend fun contar(): Int

    /** Falla si el correo ya existe (índice único). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(cuenta: CuentaEntidad)

    @Update
    suspend fun actualizar(cuenta: CuentaEntidad)

    /** La cuenta con sesión iniciada; emite null cuando no hay sesión. */
    @Query("SELECT cuenta.* FROM cuenta INNER JOIN usuario_actual ON cuenta.id = usuario_actual.usuarioId")
    fun observarActual(): Flow<CuentaEntidad?>

    /** Id de la cuenta con sesión iniciada, o null si no hay sesión. */
    @Query("SELECT usuarioId FROM usuario_actual WHERE clave = 0")
    suspend fun idActual(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun fijarActual(actual: UsuarioActualEntidad)

    @Query("DELETE FROM usuario_actual")
    suspend fun limpiarActual()
}
