package com.velok.app.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

// Implementación iOS de expect/actual: la base de datos vive en Application Support/velok, dentro
// del sandbox de la app. iOS la conserva entre aperturas, pero la carpeta está excluida de las
// copias de seguridad (iCloud y computadora): los datos se quedan solo en el dispositivo.

actual fun moduloPlataforma(): Module = module {
    single<RoomDatabase.Builder<BaseDatosVelok>> { constructorBaseDatos() }
}

fun constructorBaseDatos(): RoomDatabase.Builder<BaseDatosVelok> =
    Room.databaseBuilder<BaseDatosVelok>(name = "${carpetaSinRespaldo()}/$NOMBRE_BASE_DATOS")

/**
 * Se excluye la carpeta y no el archivo: SQLite guarda datos también en velok.db-wal y velok.db-shm.
 * Si no se puede crear o excluir, falla: es preferible a guardar datos que terminen en iCloud.
 */
@OptIn(ExperimentalForeignApi::class)
private fun carpetaSinRespaldo(): String {
    val archivos = NSFileManager.defaultManager
    val soporte = archivos.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    val carpeta: NSURL = requireNotNull(soporte?.URLByAppendingPathComponent("velok", isDirectory = true)) {
        "No se encontró la carpeta Application Support"
    }
    check(archivos.createDirectoryAtURL(carpeta, withIntermediateDirectories = true, attributes = null, error = null)) {
        "No se pudo crear la carpeta de la base de datos"
    }
    check(carpeta.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)) {
        "No se pudo excluir la base de datos de las copias de seguridad"
    }
    return requireNotNull(carpeta.path)
}
