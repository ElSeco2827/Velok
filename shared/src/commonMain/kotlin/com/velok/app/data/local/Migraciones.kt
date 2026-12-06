package com.velok.app.data.local

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.velok.app.data.local.seguridad.HashContrasenas
import com.velok.app.data.repository.DatosMock
import com.velok.app.domain.model.normalizarBusqueda

/**
 * v2 -> v3: columna `nombreBusqueda` para buscar sin acentos. Es manual (no AutoMigration) porque
 * hay que llenarla para los ejercicios que ya están guardados, y quitar acentos solo se puede
 * hacer en Kotlin. Solo toca la tabla ejercicio: planes, sesiones y cuentas no cambian.
 *
 * Se implementa sobre SQLiteConnection (el camino que usa Room con un SQLiteDriver), igual en
 * Android e iOS.
 */
val MIGRACION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `ejercicio` ADD COLUMN `nombreBusqueda` TEXT NOT NULL DEFAULT ''")

        val nombres = mutableListOf<Pair<String, String>>()
        connection.prepare("SELECT `id`, `nombre` FROM `ejercicio`").use { consulta ->
            while (consulta.step()) nombres += consulta.getText(0) to consulta.getText(1)
        }
        connection.prepare("UPDATE `ejercicio` SET `nombreBusqueda` = ? WHERE `id` = ?").use { actualizar ->
            for ((id, nombre) in nombres) {
                actualizar.bindText(1, normalizarBusqueda(nombre))
                actualizar.bindText(2, id)
                actualizar.step()
                actualizar.reset()
            }
        }
    }
}

/**
 * v3 -> v4: cada plan y cada sesión pertenecen a una cuenta (columna `cuentaId`). SQLite no permite
 * agregar con ALTER TABLE una columna obligatoria con llave foránea, así que las dos tablas se
 * recrean en el orden seguro: crear la nueva, copiar, borrar la vieja y renombrar.
 *
 * Con las llaves foráneas activas, borrar la tabla vieja borraría en cascada sus ejercicios y
 * series. Room migra con ellas desactivadas (son un ajuste de la conexión que Room activa al
 * terminar, y `PRAGMA foreign_keys` no hace nada dentro de la transacción en la que corre la
 * migración), así que aquí solo se comprueba. Si algo falla, la excepción deshace la transacción
 * completa y la base se queda como estaba.
 */
val MIGRACION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        check(connection.numero("PRAGMA foreign_keys") == 0L) {
            "Las llaves foráneas deben estar desactivadas para recrear tablas"
        }
        val cuentaId = cuentaParaDatosExistentes(connection)

        connection.execSQL(
            "CREATE TABLE `plan_nueva` (`id` TEXT NOT NULL, `orden` INTEGER NOT NULL, `nombre` TEXT NOT NULL, " +
                "`categoria` TEXT NOT NULL, `fecha` TEXT NOT NULL, `cuentaId` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`cuentaId`) REFERENCES `cuenta`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        connection.execSQL(
            "CREATE TABLE `sesion_nueva` (`id` TEXT NOT NULL, `planId` TEXT NOT NULL, `nombrePlan` TEXT NOT NULL, " +
                "`inicioMs` INTEGER NOT NULL, `finMs` INTEGER, `cuentaId` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`cuentaId`) REFERENCES `cuenta`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        // Sin cuenta es porque tampoco hay planes ni sesiones que copiar.
        if (cuentaId != null) {
            connection.ejecutar(
                "INSERT INTO `plan_nueva` (`id`, `orden`, `nombre`, `categoria`, `fecha`, `cuentaId`) " +
                    "SELECT `id`, `orden`, `nombre`, `categoria`, `fecha`, ? FROM `plan`",
                cuentaId,
            )
            connection.ejecutar(
                "INSERT INTO `sesion_nueva` (`id`, `planId`, `nombrePlan`, `inicioMs`, `finMs`, `cuentaId`) " +
                    "SELECT `id`, `planId`, `nombrePlan`, `inicioMs`, `finMs`, ? FROM `sesion`",
                cuentaId,
            )
        }
        for (tabla in listOf("plan", "sesion")) {
            connection.execSQL("DROP TABLE `$tabla`")
            connection.execSQL("ALTER TABLE `${tabla}_nueva` RENAME TO `$tabla`")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_${tabla}_cuentaId` ON `$tabla` (`cuentaId`)")
        }

        // Cada fila de foreign_key_check es una referencia rota: no debe haber ninguna.
        connection.prepare("PRAGMA foreign_key_check").use { revision ->
            check(!revision.step()) { "La migración 3 -> 4 dejó referencias rotas en ${revision.getText(0)}" }
        }
    }

    /**
     * A quién se asignan los planes y sesiones que ya existían: a la cuenta demo; si no existe, a
     * la que tiene la sesión iniciada; si no hay, a la más antigua. Sin ninguna cuenta se recrea la
     * demo con su contraseña de siempre (en hash) para no perder los datos. Devuelve null si
     * tampoco hay datos que asignar.
     */
    private fun cuentaParaDatosExistentes(connection: SQLiteConnection): String? {
        connection.texto("SELECT `id` FROM `cuenta` WHERE `correo` = '${DatosMock.CORREO_DEMO}'")?.let { return it }
        connection.texto("SELECT `usuarioId` FROM `usuario_actual` WHERE `clave` = 0")?.let { return it }
        // La tabla no guarda la fecha de registro; rowid sigue el orden en que se crearon.
        connection.texto("SELECT `id` FROM `cuenta` ORDER BY rowid LIMIT 1")?.let { return it }

        val hayDatos = connection.numero("SELECT (SELECT COUNT(*) FROM `plan`) + (SELECT COUNT(*) FROM `sesion`)") > 0
        if (!hayDatos) return null
        val demo = DatosMock.usuarioDemo.aEntidad(HashContrasenas().generar(DatosMock.CONTRASENA_DEMO))
        connection.prepare(
            "INSERT INTO `cuenta` (`id`, `nombre`, `correo`, `hashContrasena`, `fechaNacimiento`, `unidadPeso`, " +
                "`estaturaCm`, `pesoKg`, `meta`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        ).use { insertar ->
            listOf(demo.id, demo.nombre, demo.correo, demo.hashContrasena, demo.fechaNacimiento!!, demo.unidadPeso!!)
                .forEachIndexed { i, texto -> insertar.bindText(i + 1, texto) }
            insertar.bindLong(7, demo.estaturaCm!!.toLong())
            insertar.bindDouble(8, demo.pesoKg!!)
            insertar.bindText(9, demo.meta!!)
            insertar.step()
        }
        return demo.id
    }
}

private fun SQLiteConnection.ejecutar(sql: String, parametro: String) = prepare(sql).use {
    it.bindText(1, parametro)
    it.step()
}

/** Primer valor de la consulta como número. */
private fun SQLiteConnection.numero(sql: String): Long = prepare(sql).use {
    it.step()
    it.getLong(0)
}

/** Primer valor de la consulta, o null si no devuelve filas. */
private fun SQLiteConnection.texto(sql: String): String? = prepare(sql).use {
    if (it.step()) it.getText(0) else null
}

/** Migraciones manuales; la app y las pruebas las registran igual. */
fun RoomDatabase.Builder<BaseDatosVelok>.conMigraciones(): RoomDatabase.Builder<BaseDatosVelok> =
    addMigrations(MIGRACION_2_3, MIGRACION_3_4)
