package com.velok.app.data.local

import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import com.velok.app.data.repository.DatosMock
import com.velok.app.domain.model.FiltroCatalogo
import com.velok.app.domain.model.OrigenEjercicio
import com.velok.app.domain.model.ResultadoAuth
import com.velok.app.domain.model.TipoCategoria
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Migraciones de la base de datos. Cada prueba crea una base de datos real de una versión anterior
 * a partir de su esquema exportado (shared/schemas/.../N.json), le pone datos y la abre con el
 * código actual, que aplica todas las migraciones pendientes (1 -> 2 automática; 2 -> 3 y 3 -> 4
 * manuales).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigracionTest {

    /** Crea las tablas exactamente como las dejaba la [version] indicada de la app. */
    private fun crearBaseDatos(nombre: String, version: Int): SQLiteDatabase {
        val esquema = Json.parseToJsonElement(File("$CARPETA_ESQUEMAS/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val archivo = contexto.getDatabasePath(nombre).also { it.parentFile?.mkdirs() }
        val bd = SQLiteDatabase.openOrCreateDatabase(archivo, null)
        for (entidad in esquema.getValue("entities").jsonArray.map { it.jsonObject }) {
            val tabla = entidad.getValue("tableName").jsonPrimitive.content
            bd.execSQL(entidad.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", tabla))
            entidad["indices"]?.jsonArray?.forEach { indice ->
                bd.execSQL(indice.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", tabla))
            }
        }
        esquema.getValue("setupQueries").jsonArray.forEach { bd.execSQL(it.jsonPrimitive.content) }
        bd.version = version
        return bd
    }

    private fun versionFinal(nombre: String): Int =
        SQLiteDatabase.openDatabase(contexto.getDatabasePath(nombre).path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }

    @Test
    fun deLaV1ConservaPlanesSesionesYCuentas() = runTest {
        val nombre = "migracion-v1.db"
        crearBaseDatos(nombre, version = 1).use { v1 ->
            v1.execSQL("INSERT INTO ejercicio VALUES ('sentadilla-barra', 0, 'Sentadilla (Barra)', 'PIERNA', 'BARRA', 'CUADRICEPS', 'ISQUIOTIBIALES,GLUTEOS', 4, 12)")
            v1.execSQL("INSERT INTO plan VALUES ('plan-v1', 0, 'Plan de la v1', 'PIERNA', '2026-10-12')")
            v1.execSQL("INSERT INTO plan_ejercicio VALUES ('plan-v1:0', 'plan-v1', 0, 'sentadilla-barra', 90, 'Bajar lento')")
            v1.execSQL("INSERT INTO serie_plan VALUES ('plan-v1:0', 1, 0, 'NORMAL', 80.0, 10)")
            v1.execSQL("INSERT INTO sesion VALUES ('sesion-v1', 'plan-v1', 'Plan de la v1', 1760000000000, 1760002700000)")
            v1.execSQL("INSERT INTO sesion_ejercicio VALUES ('sesion-v1:0', 'sesion-v1', 0, 'sentadilla-barra', 90, '')")
            v1.execSQL("INSERT INTO serie_sesion VALUES ('sesion-v1:0', 1, 0, 'NORMAL', 82.5, 10, 1, 1, 'NORMAL', 80.0, 10)")
            v1.execSQL(
                "INSERT INTO cuenta VALUES ('usuario-v1', 'Ana', 'ana@velok.app', ?, NULL, '2000-01-15', 'KG', 160, 60.5, 'MANTENER')",
                arrayOf(hashRapido.generar("secreta123")),
            )
            v1.execSQL("INSERT INTO usuario_actual VALUES (0, 'usuario-v1')")
        }

        val repos = Repositorios(baseDatosEnArchivo(nombre))
        try {
            val ejercicio = requireNotNull(repos.ejercicios.obtenerEjercicio("sentadilla-barra"))
            assertEquals(OrigenEjercicio.EJEMPLO, ejercicio.origen)
            assertEquals(DatosMock.imagen(TipoCategoria.PIERNA), ejercicio.imagenUrl)

            val plan = requireNotNull(repos.planes.observarPlan("plan-v1").first())
            assertEquals("Plan de la v1", plan.nombre)
            assertEquals("sentadilla-barra", plan.ejercicios.single().ejercicio.id)
            assertEquals("Bajar lento", plan.ejercicios.single().nota)
            assertEquals(80.0, plan.ejercicios.single().series.single().pesoKg)
            // No se volvieron a sembrar los datos de ejemplo: la base ya tenía datos.
            assertEquals(listOf("plan-v1"), repos.planes.observarPlanes().first().map { it.id })

            val sesion = repos.sesiones.observarHistorial().first().single()
            assertEquals(82.5, sesion.ejercicios.single().series.single().pesoKg)
            assertEquals(80.0, sesion.ejercicios.single().series.single().anterior?.pesoKg)

            val usuario = requireNotNull(repos.cuentas.observarUsuarioActual().first())
            assertEquals("Ana", usuario.nombre)
            assertEquals(160, usuario.perfil?.estaturaCm)
            repos.cuentas.cerrarSesion()
            assertIs<ResultadoAuth.Exito>(repos.cuentas.ingresar("ana@velok.app", "secreta123"))

            assertNull(repos.baseDatos.sincronizacionDao().obtener())
            // También pasó por la v3: la columna de búsqueda quedó llena.
            assertEquals(listOf("sentadilla-barra"), repos.ejercicios.observarEjercicios(FiltroCatalogo(texto = "SENTADILLA")).first().map { it.id })
        } finally {
            repos.cerrar()
        }
        assertEquals(VERSION_ACTUAL, versionFinal(nombre))
    }

    @Test
    fun deLaV2LlenaLaColumnaDeBusquedaSinTocarLoDemas() = runTest {
        val nombre = "migracion-v2.db"
        crearBaseDatos(nombre, version = 2).use { v2 ->
            v2.execSQL("INSERT INTO ejercicio VALUES ('curl-biceps', 14, 'Curl de bíceps (Mancuernas)', 'BRAZOS', 'PESA', 'BICEPS', '', 4, 12, NULL, 'EJEMPLO')")
            v2.execSQL("INSERT INTO ejercicio VALUES ('jalon-polea', 11, 'Jalón al pecho (Máquina)', 'ESPALDA', 'MAQUINA', 'DORSALES', '', 4, 12, NULL, 'EJEMPLO')")
            v2.execSQL("INSERT INTO ejercicio VALUES ('0dCyly0', 0, 'Barbell seated bradford rocky press', 'HOMBROS', 'BARRA', 'HOMBROS', '', 4, 12, 'https://static.exercisedb.dev/media/0dCyly0.gif', 'EXERCISEDB')")
            v2.execSQL("INSERT INTO plan VALUES ('plan-v2', 0, 'Brazos', 'BRAZOS', '2026-11-01')")
            v2.execSQL("INSERT INTO plan_ejercicio VALUES ('plan-v2:0', 'plan-v2', 0, 'curl-biceps', 60, '')")
            v2.execSQL("INSERT INTO serie_plan VALUES ('plan-v2:0', 1, 0, 'NORMAL', 12.5, 12)")
            v2.execSQL("INSERT INTO sincronizacion_catalogo VALUES (0, 1794978612050, NULL, 0)")
        }

        val repos = Repositorios(baseDatosEnArchivo(nombre))
        try {
            val dao = repos.baseDatos.ejercicioDao()
            assertEquals("curl de biceps (mancuernas)", dao.porId("curl-biceps")?.nombreBusqueda)
            assertEquals("jalon al pecho (maquina)", dao.porId("jalon-polea")?.nombreBusqueda)
            assertEquals("barbell seated bradford rocky press", dao.porId("0dCyly0")?.nombreBusqueda)

            // El catálogo visible (ExerciseDB) se puede buscar; los de ejemplo siguen para el plan.
            assertEquals(listOf("0dCyly0"), repos.ejercicios.observarEjercicios(FiltroCatalogo(texto = "BRADFORD")).first().map { it.id })
            // La base no tenía cuentas: la migración a la v4 recreó la demo, con su contraseña.
            assertIs<ResultadoAuth.Exito>(repos.entrarConDemo())
            val plan = requireNotNull(repos.planes.observarPlan("plan-v2").first())
            assertEquals("Curl de bíceps (Mancuernas)", plan.ejercicios.single().ejercicio.nombre)
            assertEquals(12.5, plan.ejercicios.single().series.single().pesoKg)
            assertEquals(1794978612050, repos.baseDatos.sincronizacionDao().obtener()?.ultimaDescargaMs)
        } finally {
            repos.cerrar()
        }
        assertEquals(VERSION_ACTUAL, versionFinal(nombre))
    }

    // ---------------------------------------------------------------- v3 -> v4

    private fun SQLiteDatabase.insertarCuenta(id: String, correo: String) = execSQL(
        "INSERT INTO cuenta VALUES (?, 'Nombre', ?, ?, NULL, '2000-01-15', 'KG', 160, 60.5, 'MANTENER')",
        arrayOf(id, correo, hashRapido.generar("secreta123")),
    )

    /** 3 planes y 4 sesiones, cada uno con 2 ejercicios de 3 series. */
    private fun SQLiteDatabase.insertarPlanesYSesiones() {
        for (e in 0..1) {
            execSQL("INSERT INTO ejercicio VALUES ('ej-$e', $e, 'Ejercicio $e', 'PIERNA', 'BARRA', 'CUADRICEPS', '', 4, 12, NULL, 'EJEMPLO', 'ejercicio $e')")
        }
        for (p in 0..2) {
            execSQL("INSERT INTO plan VALUES ('plan-$p', $p, 'Plan $p', 'PIERNA', '2026-11-0${p + 1}')")
            for (e in 0..1) {
                execSQL("INSERT INTO plan_ejercicio VALUES ('plan-$p:$e', 'plan-$p', $e, 'ej-$e', 90, 'nota $p-$e')")
                for (s in 1..3) execSQL("INSERT INTO serie_plan VALUES ('plan-$p:$e', $s, ${s - 1}, 'NORMAL', ${10.0 * s + p}, 12)")
            }
        }
        for (n in 0..3) {
            // La última es de un plan que ya se borró: el historial debe conservarla.
            val planId = if (n == 3) "plan-borrado" else "plan-$n"
            execSQL("INSERT INTO sesion VALUES ('sesion-$n', '$planId', 'Plan $n', ${1_760_000_000_000 + n}, ${if (n == 2) "NULL" else "1760002700000"})")
            for (e in 0..1) {
                execSQL("INSERT INTO sesion_ejercicio VALUES ('sesion-$n:$e', 'sesion-$n', $e, 'ej-$e', 90, '')")
                for (s in 1..3) execSQL("INSERT INTO serie_sesion VALUES ('sesion-$n:$e', $s, ${s - 1}, 'NORMAL', 50.5, 10, 1, $s, 'NORMAL', 48.0, 10)")
            }
        }
    }

    private fun SQLiteDatabase.conteos(): Map<String, Long> =
        TABLAS_DE_DATOS.associateWith { DatabaseUtils.longForQuery(this, "SELECT COUNT(*) FROM $it", null) }

    /** Abre la base con el código actual (la migra), ejecuta [bloque] y devuelve sus conteos finales. */
    private suspend fun migrar(nombre: String, bloque: suspend (Repositorios) -> Unit): Map<String, Long> {
        val repos = Repositorios(baseDatosEnArchivo(nombre))
        try {
            bloque(repos)
        } finally {
            repos.cerrar()
        }
        assertEquals(VERSION_ACTUAL, versionFinal(nombre))
        return SQLiteDatabase.openDatabase(contexto.getDatabasePath(nombre).path, null, SQLiteDatabase.OPEN_READONLY).use { bd ->
            bd.rawQuery("PRAGMA foreign_key_check", null).use { assertEquals(0, it.count, "referencias rotas") }
            bd.conteos()
        }
    }

    @Test
    fun deLaV3AsignaTodoALaCuentaDemoSinPerderNingunaFila() = runTest {
        val nombre = "migracion-v3.db"
        val antes = crearBaseDatos(nombre, version = 3).use { v3 ->
            // La demo no es la más antigua ni la que tiene la sesión iniciada, y aun así es la elegida.
            v3.insertarCuenta("usuario-ana", "ana@velok.app")
            v3.insertarCuenta("usuario-demo", DatosMock.CORREO_DEMO)
            v3.execSQL("INSERT INTO usuario_actual VALUES (0, 'usuario-ana')")
            v3.insertarPlanesYSesiones()
            v3.conteos()
        }
        assertEquals(
            mapOf("plan" to 3L, "plan_ejercicio" to 6L, "serie_plan" to 18L, "sesion" to 4L, "sesion_ejercicio" to 8L, "serie_sesion" to 24L, "cuenta" to 2L),
            antes,
        )

        val despues = migrar(nombre) { repos ->
            // Ana, que tenía la sesión iniciada, la conserva y empieza sin datos.
            assertEquals("usuario-ana", repos.cuentas.observarUsuarioActual().first()?.id)
            assertEquals(emptyList(), repos.planes.observarPlanes().first())
            assertEquals(emptyList(), repos.sesiones.observarHistorial().first())

            repos.cuentas.cerrarSesion()
            assertIs<ResultadoAuth.Exito>(repos.cuentas.ingresar(DatosMock.CORREO_DEMO, "secreta123"))
            val planes = repos.planes.observarPlanes().first()
            assertEquals(listOf("plan-0", "plan-1", "plan-2"), planes.map { it.id })
            assertEquals("nota 2-1", planes[2].ejercicios[1].nota)
            assertEquals(listOf(12.0, 22.0, 32.0), planes[2].ejercicios[1].series.map { it.pesoKg })

            val historial = repos.sesiones.observarHistorial().first()
            assertEquals(listOf("sesion-0", "sesion-1", "sesion-2", "sesion-3"), historial.map { it.id })
            assertNull(historial[2].fin)
            assertEquals("plan-borrado", historial[3].planId)
            assertTrue(historial.all { s -> s.ejercicios.size == 2 && s.ejercicios.all { it.series.size == 3 } })
        }
        assertEquals(antes, despues)

        // Las tablas hijas siguen ligadas a las recreadas: borrar un plan borra lo suyo y nada más.
        val trasBorrar = migrar(nombre) { it.planes.eliminarPlan("plan-0") }
        assertEquals(antes + mapOf("plan" to 2L, "plan_ejercicio" to 4L, "serie_plan" to 12L), trasBorrar)
    }

    @Test
    fun deLaV3SinCuentaDemoUsaLaDeLaSesionIniciada() = runTest {
        val nombre = "migracion-v3-sesion.db"
        val antes = crearBaseDatos(nombre, version = 3).use { v3 ->
            v3.insertarCuenta("usuario-ana", "ana@velok.app")
            v3.insertarCuenta("usuario-beto", "beto@velok.app")
            v3.execSQL("INSERT INTO usuario_actual VALUES (0, 'usuario-beto')")
            v3.insertarPlanesYSesiones()
            v3.conteos()
        }
        assertEquals(antes, migrar(nombre) { assertEquals(3, it.planes.observarPlanes().first().size) })
    }

    @Test
    fun deLaV3SinDemoNiSesionUsaLaCuentaMasAntigua() = runTest {
        val nombre = "migracion-v3-antigua.db"
        val antes = crearBaseDatos(nombre, version = 3).use { v3 ->
            // El id de la más antigua no es el primero en orden alfabético.
            v3.insertarCuenta("usuario-zoe", "zoe@velok.app")
            v3.insertarCuenta("usuario-ana", "ana@velok.app")
            v3.insertarPlanesYSesiones()
            v3.conteos()
        }
        val despues = migrar(nombre) { repos ->
            repos.cuentas.ingresar("ana@velok.app", "secreta123")
            assertEquals(0, repos.planes.observarPlanes().first().size)
            repos.cuentas.ingresar("zoe@velok.app", "secreta123")
            assertEquals(3, repos.planes.observarPlanes().first().size)
            assertEquals(4, repos.sesiones.observarHistorial().first().size)
        }
        assertEquals(antes, despues)
    }

    @Test
    fun deLaV3SinNingunaCuentaRecreaLaDemoConSuContrasenaEnHash() = runTest {
        val nombre = "migracion-v3-sin-cuentas.db"
        val antes = crearBaseDatos(nombre, version = 3).use { v3 ->
            v3.insertarPlanesYSesiones()
            v3.conteos()
        }
        val despues = migrar(nombre) { repos ->
            val hash = requireNotNull(repos.baseDatos.cuentaDao().porCorreo(DatosMock.CORREO_DEMO)).hashContrasena
            assertTrue(hash.startsWith("pbkdf2-sha256$"))
            assertEquals(DatosMock.usuarioDemo, assertIs<ResultadoAuth.Exito>(repos.entrarConDemo()).usuario)
            assertEquals(3, repos.planes.observarPlanes().first().size)
        }
        assertEquals(antes + ("cuenta" to 1L), despues)
    }

    @Test
    fun deLaV3VaciaSeSiembraNormalmente() = runTest {
        val nombre = "migracion-v3-vacia.db"
        crearBaseDatos(nombre, version = 3).close()
        migrar(nombre) { repos ->
            repos.entrarConDemo()
            assertEquals(DatosMock.planes, repos.planes.observarPlanes().first())
        }
    }

    private companion object {
        /** Ruta relativa al módulo shared (directorio de trabajo de las pruebas). */
        const val CARPETA_ESQUEMAS = "schemas/com.velok.app.data.local.BaseDatosVelok"
        const val VERSION_ACTUAL = 4

        val TABLAS_DE_DATOS =
            listOf("plan", "plan_ejercicio", "serie_plan", "sesion", "sesion_ejercicio", "serie_sesion", "cuenta")
    }
}
