# Velok

[![CI](https://github.com/ElSeco2827/Velok/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ElSeco2827/Velok/actions/workflows/ci.yml)

App de gimnasio para el seguimiento de sesiones de entrenamiento, hecha con Kotlin Multiplatform
para Android e iOS con una sola base de UI compartida.

> Proyecto escolar del Instituto Tecnológico de Jiquilpan (TecNM). No es un servicio comercial.

La app incluye:
- **Cuentas:** registro, inicio de sesión, recuperación de contraseña y cuestionario inicial.
- **Inicio:** actividad del día (pasos, distancia, calorías activas y ritmo cardiaco) y planes.
- **Planes y entrenamiento:** crear y editar planes, y registrar sesiones con series, descansos y
  volumen, en kg o lb.
- **Ejercicio:** catálogo de 1,500 ejercicios con imagen, buscador y filtros; funciona sin internet.
- **Actividad y Perfil:** gráficas de progreso calculadas del historial.

De dónde salen los datos:
- **Planes, historial y cuentas:** base de datos local (Room); se conservan al cerrar la app, cada
  cuenta ve solo lo suyo y no se incluyen en las copias de seguridad del sistema.
- **Catálogo:** API gratuita de [ExerciseDB](https://oss.exercisedb.dev), guardada en el dispositivo.
- **Actividad del día:** Health Connect (Android) o HealthKit (iOS), solo lectura y con permiso.

El inicio de sesión con Google es una simulación. Los repositorios `Mock*` solo se usan en pruebas y
vistas previas.

**Cuenta demo:** `checo@velok.app` / `velok2026`. La guía para presentar la app está en
[`docs/AVANCE-03.md`](docs/AVANCE-03.md#10-guía-de-demo-paso-a-paso).

El diseño de referencia está en [`docs/diseno/`](docs/diseno).

📄 **Documentos de avance:**
- [`docs/AVANCE-01.md`](docs/AVANCE-01.md) (entrega 1): todo lo implementado al inicio, la
  arquitectura, cómo agregar pantallas, el flujo de trabajo con Git y los pendientes.
- [`docs/AVANCE-02.md`](docs/AVANCE-02.md) (entrega 2): las pantallas del segundo diseño, el modelo
  de negocio, las reglas y pruebas nuevas, y los pendientes actualizados.
- [`docs/AVANCE-03.md`](docs/AVANCE-03.md) (entrega 3): cuentas, base de datos local, catálogo de
  ExerciseDB, búsqueda, kg/lb y datos de salud; guía de demo y pasos para probar en iOS.

## Stack

| Área | Tecnología |
|---|---|
| Lenguaje y plataformas | Kotlin Multiplatform (Android, iOS) |
| UI | Compose Multiplatform + Material 3 |
| Arquitectura | Clean Architecture (domain / data / presentation) + MVVM |
| Estado | ViewModel multiplataforma + `StateFlow` |
| Navegación | Navigation Compose (rutas tipadas) |
| Inyección de dependencias | Koin |
| Base de datos | Room multiplataforma (SQLite) |
| Red | Ktor + kotlinx-serialization |
| Imágenes | Coil 3 |
| Datos de salud | Health Connect (Android) y HealthKit (iOS) |
| Fechas | kotlinx-datetime |
| Pruebas | kotlin-test, Robolectric y Ktor MockEngine |

Las versiones exactas están en [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## Estructura

```
androidApp/   Punto de entrada Android (MainActivity, VelokApplication)
iosApp/       Punto de entrada iOS (Xcode / SwiftUI)
shared/
  src/commonMain/kotlin/com/velok/app/
    domain/        Modelos, reglas, interfaces de repositorio y casos de uso
    data/          Base de datos (local), API (remote), datos de salud (salud) y repositorios
    di/            Módulos de Koin
    presentation/  Tema, navegación, componentes y pantallas
  src/commonMain/composeResources/  Textos, íconos e imágenes
  src/androidMain, src/iosMain      Código específico de plataforma (expect/actual)
  src/commonTest, src/androidHostTest  Pruebas
  schemas/                          Esquema de cada versión de la base de datos
```

## Requisitos

- Android Studio (con el plugin de Kotlin Multiplatform) y JDK 21 (Gradle lo descarga
  automáticamente si no está instalado).
- Un emulador o teléfono con **Android 8.0 (API 26) o superior**. Los datos de salud necesitan
  Android 9 o superior; desde Android 14, Health Connect ya viene incluido.
- Para iOS **no hace falta una Mac**: GitHub Actions compila la app para el simulador y se prueba en el
  navegador con Appetize. Con una Mac también se puede abrir en Xcode
  ([pasos](docs/AVANCE-03.md#11-cómo-probar-en-ios)).
