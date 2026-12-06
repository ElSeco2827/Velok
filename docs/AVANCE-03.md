# Velok — Avance 03 (Entrega 3)

Documento para el equipo y el profesor: qué cambió desde la segunda entrega, cómo funciona por
dentro y qué falta. Continúa al [Avance 01](AVANCE-01.md) y al [Avance 02](AVANCE-02.md); lo que no
cambió (cómo agregar una pantalla, flujo de Git, reglas de los planes y las gráficas) se explica allá.

> Todo lo descrito aquí existe en el repositorio a la fecha de este documento. Lo que falta está en
> la sección [Pendientes y siguientes pasos](#13-pendientes-y-siguientes-pasos).

## Contenido

1. [Resumen de la entrega](#1-resumen-de-la-entrega)
2. [Qué se implementó](#2-qué-se-implementó)
3. [Arquitectura actualizada](#3-arquitectura-actualizada)
4. [Multiplataforma: código específico de cada plataforma](#4-multiplataforma-código-específico-de-cada-plataforma)
5. [Modelo de datos](#5-modelo-de-datos)
6. [Reglas de negocio nuevas](#6-reglas-de-negocio-nuevas)
7. [Seguridad y privacidad](#7-seguridad-y-privacidad)
8. [Cómo se cumple cada criterio de evaluación](#8-cómo-se-cumple-cada-criterio-de-evaluación)
9. [Pruebas y verificación](#9-pruebas-y-verificación)
10. [Guía de demo paso a paso](#10-guía-de-demo-paso-a-paso)
11. [Cómo probar en iOS](#11-cómo-probar-en-ios)
12. [Decisiones técnicas](#12-decisiones-técnicas)
13. [Pendientes y siguientes pasos](#13-pendientes-y-siguientes-pasos)

---

## 1. Resumen de la entrega

En la entrega 2 la app ya se veía completa, pero **todos los datos eran simulados y se perdían al
cerrarla**. En esta entrega Velok pasó a guardar y leer datos reales:

| Antes (entrega 2) | Ahora (entrega 3) |
|---|---|
| La app abría directo en Inicio, con un usuario fijo | **Cuentas**: registro, inicio de sesión, recuperación y cuestionario inicial |
| Planes e historial en memoria: se perdían al cerrar | **Base de datos local** (Room): todo se conserva |
| 21 ejercicios de ejemplo | **1,500 ejercicios con imagen** descargados de ExerciseDB, que también se ven sin internet |
| Buscar = filtrar por equipo | **Buscador** por nombre, músculo o categoría, combinado con el equipo |
| Todo en kilogramos | **kg o lb**, a elección del usuario, en toda la app |
| Pasos, calorías y ritmo cardiaco inventados | Datos reales de **Health Connect** (Android) o **HealthKit** (iOS), con permiso |
| Un solo ejemplo de código por plataforma (`Platform`) | **10 declaraciones `expect`** con su versión para cada plataforma |

En números, contados del código:

| | Entrega 2 | Entrega 3 |
|---|---|---|
| Pantallas (`XxxScreen`) | 10 | **18** |
| Casos de uso | 16 | **25** (11 nuevos, 2 eliminados) |
| Interfaces de repositorio | 5 | **6** |
| Pruebas automáticas | 29 | **140** |
| Base de datos | No había | **Versión 4**, 10 tablas |
| Android mínimo (`minSdk`) | 24 (Android 7) | **26** (Android 8) |

---

## 2. Qué se implementó

Las rutas de archivos son relativas a `shared/src/commonMain/kotlin/com/velok/app/`, salvo que se
indique otra cosa.

### 2.1 Flujo de cuenta y cuestionario inicial

Siete pantallas nuevas, antes de llegar a la barra inferior:

| Pantalla | Qué hace | Diseño | Archivo (`presentation/`) |
|---|---|---|---|
| Carga | Muestra el águila al menos 1.2 s mientras decide a dónde ir | `Pagina inicial (Cargando).png` | `carga/CargaScreen.kt` |
| Selección de inicio | Registrarse con Google o con correo, o iniciar sesión | `Seleccion de inicio.png` | `bienvenida/BienvenidaScreen.kt` |
| Inicio de sesión | Correo y contraseña, con errores bajo cada campo | `Inicio de sesion.png` y `... con error.png` | `ingreso/IngresoScreen.kt` |
| Registro | Nombre, correo y contraseña dos veces | `Registro con correo electronico.png` y `... error.png` | `registro/RegistroScreen.kt` |
| Recuperación | Cambia la contraseña y deja la sesión iniciada | `Recuperacion de contraseña.png` | `recuperacion/RecuperacionScreen.kt` |
| Textos legales | Términos y condiciones, y Aviso de privacidad | `Terminos y condiciones.png`, `Politicas de privacidad.png` | `legal/DocumentoLegalScreen.kt` |
| Cuestionario inicial | 5 pasos: nacimiento, unidad, estatura, peso y meta | `Formulario *.png` (5 diseños) | `formulario/FormularioScreen.kt` |

Detalles importantes:

- **A dónde entra cada quien** lo decide una sola regla del dominio, `destinoPara(usuario)`: sin
  sesión → Selección de inicio; con sesión pero sin cuestionario → Cuestionario; con todo → Inicio.
- **"Atrás" no regresa al formulario de cuenta.** Al entrar a la app se borra la pila de navegación.
  Dentro del cuestionario, "atrás" regresa al paso anterior.
- **Validación en el dominio.** Los casos de uso validan con `ReglasCuenta` y `ReglasPerfil`
  (`domain/validacion/Reglas.kt`) y devuelven un error por campo; la pantalla solo lo traduce a texto.
- **Iniciar sesión con Google es una simulación**: crea o abre una cuenta local de ejemplo. No se
  conecta con Google.
- En el editor del plan, el menú **⋮** de cada ejercicio quedó como en el diseño: *Borrar ejercicio*,
  *Borrar rutina* y *Reiniciar ejercicio*.

### 2.2 Persistencia local con Room

**Room** es la librería de Google para usar **SQLite**, una base de datos que vive en un archivo
dentro del teléfono (`velok.db`). Se usa su versión multiplataforma, así que las tablas y las
consultas se escriben **una sola vez** para Android e iOS.

- **Qué se guarda:** planes, historial de entrenamientos, catálogo de ejercicios y cuentas.
- **Datos iniciales.** La primera vez, `SembradorDatos` copia los datos de ejemplo de `DatosMock`:
  21 ejercicios y la cuenta demo con sus 4 planes y 42 días de historial. Solo lo hace si la tabla de
  ejercicios está vacía, así los planes que borres no reaparecen. Las cuentas nuevas empiezan vacías.
- **La sesión se conserva.** Quién inició sesión se guarda en la tabla `usuario_actual`. Al reabrir
  la app se entra directo.
- **Cerrar sesión**, en Perfil, con confirmación. Vuelve a Selección de inicio y limpia la pila. No
  borra los datos del teléfono.
- **Contraseñas con hash.** Nunca se guarda la contraseña, sino un hash PBKDF2 (ver
  [Seguridad y privacidad](#7-seguridad-y-privacidad)).

Las pantallas casi no cambiaron: los repositorios `Local*` implementan las mismas interfaces que los
`Mock*`, y el cambio se hizo en `di/Modulos.kt`. Los mocks siguen existiendo para pruebas y vistas
previas.

### 2.3 Catálogo de ExerciseDB

El catálogo viene de [ExerciseDB](https://oss.exercisedb.dev), una API gratuita que no pide clave. La
app la consulta con **Ktor**, un cliente HTTP multiplataforma.

**Estrategia "primero local":** las pantallas *nunca* esperan a internet. Siempre leen de la base de
datos, y la descarga la va llenando en segundo plano.

```mermaid
sequenceDiagram
    participant VM as EjercicioViewModel
    participant R as LocalEjercicioRepository
    participant BD as Room
    participant S as SincronizadorCatalogo
    participant API as API ExerciseDB

    VM->>R: observarEjercicios(filtro)
    R->>S: iniciarUnaVez(), en segundo plano
    R->>BD: buscar()
    BD-->>VM: lo que ya está guardado
    loop Cada página de 25 ejercicios
        S->>API: GET /exercises con limit y after
        API-->>S: JSON
        S->>BD: guarda la página y el cursor
        BD-->>VM: la lista se actualiza sola
    end
```

- **Descarga paginada.** La API entrega como máximo 25 ejercicios por petición: 60 páginas para los
  1,500. Entre una y otra se espera **1 segundo** para no saturar un servicio gratuito.
- **Si algo falla** (sin internet, servidor caído, demasiadas peticiones o respuesta inválida), se
  detiene sin reintentar y continúa **desde donde se quedó** la próxima vez que se abra la app.
- **Solo se vuelve a descargar** si pasaron más de **7 días**.
- **Sin internet la primera vez**, se ven los 21 ejercicios de ejemplo y un aviso discreto.
- **Traducción.** El nombre queda en inglés, como lo manda la API; categoría, equipo y músculos se
  convierten a nuestros enums y se ven en español (`data/remote/MapeoExerciseDb.kt`).
- **Los ejercicios de ejemplo** se ocultan del catálogo cuando ya hay de ExerciseDB, pero siguen
  guardados porque los planes y el historial los usan.

**GIF animados.** Las imágenes son GIF. En **Android se animan**; en **iOS se ven fijos**, porque el
complemento de Coil que los anima (`coil-gif`) solo se publica para Android. Los que ya se vieron
quedan en caché y se muestran sin internet.

**Migraciones.** Cuando cambian las tablas hay que convertir la base de datos de quien ya tenía la
app instalada, sin perder sus datos:

| De → a | Qué cambió | Tipo |
|---|---|---|
| v1 → v2 | Columnas `imagenUrl` y `origen` en `ejercicio`; tabla `sincronizacion_catalogo` | Automática: Room la genera |
| v2 → v3 | Columna `nombreBusqueda` en `ejercicio` | Manual: hay que calcularla para cada ejercicio ya guardado |
| v3 → v4 | Columna `cuentaId` en `plan` y `sesion` | Manual: hay que decidir de quién son los datos que ya existían (ver [2.6](#26-correcciones-datos-por-cuenta-privacidad-y-perfil)) |

### 2.4 Búsqueda de ejercicios y unidad kg/lb

**Búsqueda**
- Está arriba de los chips en la pestaña Ejercicio, y también en la hoja "Agregar ejercicio" del editor.
- No distingue mayúsculas ni acentos, y se combina con el equipo seleccionado.
- **También entiende español:** "tríceps" encuentra los ejercicios cuyo músculo principal es Tríceps,
  aunque su nombre en inglés no lo diga.
- Se hace **en la base de datos** y no en memoria, y espera 300 ms a que dejes de escribir.

**Unidad kg/lb**
- Se elige en el cuestionario y se cambia en **Perfil → Unidad de peso**. Se refleja al instante en
  el editor, el entrenamiento (columnas, ANTERIOR y volumen), el detalle del ejercicio y Progreso.
- **Los pesos siempre se guardan en kg**; solo se convierten al mostrarlos y al escribirlos. Lo que
  escribes no se redondea, por eso 135 lb se guardan como 61.2349… kg y vuelven a verse como 135 lb.
- La tarjeta Resumen muestra ahora "Última sesión: …" con su unidad, porque la gráfica no tiene números.

### 2.5 Actividad diaria con Health Connect y HealthKit

La tarjeta "Actividad diaria" (Inicio y Progreso) lee los datos del día que ya tiene el teléfono:
**pasos, distancia, calorías activas y ritmo cardiaco**. Las mini gráficas usan los valores por hora.

La tarjeta **nunca muestra números inventados**. Según el caso se ve:

| Situación | Qué muestra la tarjeta |
|---|---|
| Aún no hay permiso | Botón "Conectar datos de salud" |
| El usuario rechazó el permiso | Un mensaje, "Abrir ajustes de Health Connect" (solo Android) e "Intentar de nuevo" |
| Android 9 a 13 sin Health Connect | Un mensaje y "Abrir Play Store" |
| El dispositivo no lo soporta | Un mensaje; el resto de la app funciona igual |
| Hay permiso | Los datos del día; las métricas sin mediciones muestran "--", no 0 |

- **El anillo** compara los pasos del día con una meta de **8,000** (`META_PASOS_DIARIOS`). Es un
  valor de referencia, no una recomendación médica.
- **Solo lectura:** la app pide 4 permisos de lectura y ninguno de escritura.
- **Aviso de privacidad:** Google exige poder verlo desde el diálogo de permisos. Lo abre
  `PoliticaPrivacidadSaludActivity` (en `androidApp`).
- **Datos de prueba:** un emulador no cuenta pasos, así que hay una pantalla que los inserta,
  `DatosPruebaSaludActivity`. Está en `androidApp/src/debug`, por lo que **no existe en la versión
  release**. Su uso está en la [guía de demo](#10-guía-de-demo-paso-a-paso).
- **Los datos de salud son del teléfono, no de la cuenta.** Los guarda el sistema y el permiso se le da
  a la app, así que todas las cuentas de Velok en ese teléfono ven los mismos pasos.

### 2.6 Correcciones: datos por cuenta, privacidad y Perfil

Al escribir la primera versión de este documento se detectaron cuatro problemas, ya corregidos:

| Problema | Corrección |
|---|---|
| Todas las cuentas del teléfono veían los mismos planes e historial | Cada plan y cada sesión pertenecen a una cuenta. El catálogo sigue siendo compartido |
| El Aviso de privacidad decía que los datos estaban solo en el dispositivo, pero el sistema podía copiarlos a la nube | Se desactivaron las copias en Android (nube y cambio de teléfono) y en iOS (iCloud), y se actualizó el aviso |
| Recuperar la contraseña parecía seguro sin serlo | La pantalla avisa que no se verifica la identidad. Sigue siendo una [limitación](#límites-conocidos) |
| La edad, estatura, peso y meta se guardaban, pero no se veían | Perfil los muestra en "Mis datos" y se pueden editar (`editarperfil/EditarPerfilScreen.kt`) |

**Cómo se separan los datos.** Las consultas filtran en SQL por la cuenta con sesión iniciada:

```sql
SELECT * FROM plan
WHERE cuentaId = (SELECT usuarioId FROM usuario_actual WHERE clave = 0)
ORDER BY orden
```

Como la consulta también lee `usuario_actual`, Room la repite sola cuando cambia la sesión: al entrar
otra cuenta, las pantallas muestran sus datos. Ninguna interfaz del dominio tuvo que cambiar.

**La migración v3 → v4** recrea las tablas `plan` y `sesion`: crea la nueva, copia, borra la vieja y
renombra. Con las llaves foráneas activas, borrar la vieja borraría en cascada los ejercicios y series;
Room migra con ellas desactivadas, y la migración lo comprueba antes de empezar. Al final ejecuta
`PRAGMA foreign_key_check`. Si algo falla, se deshace todo y la base queda como estaba.

Los datos que ya existían se asignan a la cuenta demo; si no existe, a la que tiene la sesión iniciada;
si no hay, a la más antigua. Si no hubiera ninguna cuenta, se recrea la demo.

---

## 3. Arquitectura actualizada

Se mantiene **Clean Architecture + MVVM** (explicada en el [Avance 01](AVANCE-01.md#3-arquitectura)).
Lo nuevo está en la capa de datos, que pasó de una sola fuente simulada a **tres fuentes reales**.

### 3.1 Capas y fuentes de datos

```mermaid
flowchart TB
    subgraph presentation["presentation/ (Compose)"]
        SC["18 pantallas"] --> VM["17 ViewModels<br/>StateFlow de UiState"]
    end
    subgraph domain["domain/ (Kotlin puro)"]
        UC["25 casos de uso"]
        REG["Reglas puras<br/>model, calculo, validacion"]
        IF["6 interfaces de repositorio"]
        UC --> REG
        UC --> IF
    end
    subgraph data["data/"]
        LOC["Repositorios Local<br/>Plan, Sesion, Ejercicio, Cuenta"]
        SYNC["SincronizadorCatalogo<br/>y ClienteExerciseDb"]
        SAL["HealthConnectActividadRepository<br/>HealthKitActividadRepository"]
    end
    subgraph fuentes["Fuentes de datos"]
        ROOM[("Room / SQLite<br/>velok.db")]
        API["API ExerciseDB<br/>por internet, con Ktor"]
        HC["Health Connect<br/>(Android)"]
        HK["HealthKit<br/>(iOS)"]
    end

    VM --> UC
    LOC -. "implementa" .-> IF
    SAL -. "implementa" .-> IF
    LOC --> ROOM
    LOC -- "inicia la descarga" --> SYNC
    SYNC --> API
    SYNC -- "guarda" --> ROOM
    SAL --> HC
    SAL --> HK
```

La flecha punteada "implementa" es la clave: el dominio define **qué** necesita (una interfaz) y la
capa de datos decide **cómo** lo consigue. Por eso se pudo pasar de datos simulados a una base de
datos sin rehacer las pantallas.

**Koin** conecta todo en `di/Modulos.kt`, con cinco módulos: `moduloPlataforma()`, `moduloSalud()`,
`dataModule`, `domainModule` y `presentationModule`. Los dos primeros cambian según la plataforma.

### 3.2 Navegación raíz

Ahora hay **dos niveles de navegación**. `NavegacionRaiz` maneja la entrada a la app y
`PantallaPrincipal` contiene la barra inferior con sus pestañas (su mapa está en el
[Avance 02](AVANCE-02.md#mapa-de-navegación)).

```mermaid
flowchart LR
    C["Carga"] --> D{"destinoPara(usuario)"}
    D -- "sin sesión" --> B["Selección de inicio"]
    D -- "sesión sin cuestionario" --> F["Cuestionario inicial"]
    D -- "sesión y cuestionario" --> P["Pantalla principal<br/>barra inferior"]

    B -- "Iniciar sesión" --> I["Inicio de sesión"]
    B -- "Registro con correo" --> R["Registro"]
    B -- "Google (simulado)" --> E{"¿Cuestionario<br/>completo?"}
    I -- "¿Olvidaste tu contraseña?" --> RE["Recuperación"]
    R -- "enlaces" --> L["Términos / Privacidad"]
    I --> E
    RE --> E
    R --> E
    E -- "no" --> F
    E -- "sí" --> P
    F -- "5 pasos" --> P
    P -- "Cerrar sesión" --> B
```

---

## 4. Multiplataforma: código específico de cada plataforma

Casi toda la app está en `commonMain` y es idéntica en Android e iOS. Cuando algo depende del
sistema, se usa uno de estos mecanismos:

- **`expect` / `actual`:** en `commonMain` se declara *qué* existe (`expect`) y cada plataforma
  escribe su versión (`actual`). Si a una le falta, el proyecto no compila.
- **Interfaz + implementaciones:** una interfaz común y una clase distinta por plataforma, que Koin
  elige al arrancar.

### 4.1 Declaraciones `expect` (10)

Las rutas de la columna **Archivos** parten de `kotlin/com/velok/app/` dentro de cada carpeta
(`commonMain`, `androidMain`, `iosMain`). La versión de Android termina en `.android.kt` y la de iOS
en `.ios.kt`.

| # | Declaración | En Android | En iOS | Archivos |
|---|---|---|---|---|
| 1 | `getPlatform()`: nombre del sistema; **se ve en Perfil** | `Build.VERSION` ("Android 35") | `UIDevice` (nombre y versión) | `Platform` |
| 2 | `moduloPlataforma()`: dónde vive la base de datos | `context.getDatabasePath` | Application Support, en una carpeta excluida de iCloud | `data/local/ModuloPlataforma` |
| 3 | `ConstructorBaseDatos`: crea la base de datos | Lo **genera Room** al compilar | Lo **genera Room** al compilar | `data/local/BaseDatosVelok.kt` (solo el `expect`) |
| 4 | `derivarPbkdf2Sha256()`: hash de contraseñas | `javax.crypto` | CommonCrypto | `data/local/seguridad/HashContrasenas` |
| 5 | `bytesAleatoriosSeguros()`: sal aleatoria del hash | `SecureRandom` | `SecRandomCopyBytes` | `data/local/seguridad/HashContrasenas` |
| 6 | `motorHttp()`: motor de las peticiones a internet | OkHttp | Darwin (`NSURLSession`) | `data/remote/ClienteHttp` |
| 7 | `agregarDecodificadorGif()`: animar los GIF | `coil-gif`: se animan | No hace nada: imagen fija | `presentation/util/CargadorImagenes` |
| 8 | `moduloSalud()`: de dónde salen los datos de salud | Registra Health Connect | Registra HealthKit | `data/salud/ModuloSalud` |
| 9 | `rememberSolicitarPermisosSalud()`: pedir el permiso | Diálogo de Health Connect | `requestAuthorization` de HealthKit | `presentation/salud/PermisosSalud` |
| 10 | `rememberAbrirAjustesSalud()`: abrir los ajustes del permiso | Ajustes de Health Connect | `null`: Apple no lo permite, así que no hay botón | `presentation/salud/PermisosSalud` |

### 4.2 Interfaz + implementaciones

| Interfaz común | En Android | En iOS |
|---|---|---|
| `ActividadRepository` (`domain/repository/`) | `HealthConnectActividadRepository` (`androidMain/.../data/salud/`) | `HealthKitActividadRepository` (`iosMain/.../data/salud/`) |
| `Platform` (`Platform.kt`) | `AndroidPlatform` | `IOSPlatform` |

### 4.3 Puntos de entrada y piezas de una sola plataforma

| Pieza | Plataforma | Para qué |
|---|---|---|
| `androidApp/`: `VelokApplication`, `MainActivity` | Android | Inicia Koin y muestra `App()` |
| `iosApp/` (Swift) y `iosMain/.../MainViewController.kt` | iOS | Inicia Koin y muestra la misma `App()` dentro de SwiftUI |
| `androidMain/.../data/salud/PermisosHealthConnect.kt` | Android | Lista de los 4 permisos de lectura |
| `androidApp/.../PoliticaPrivacidadSaludActivity.kt` | Android | Aviso de privacidad que exige Health Connect |
| `androidApp/src/debug/.../DatosPruebaSaludActivity.kt` | Android, solo debug | Insertar datos de salud de prueba |

### 4.4 Ejemplo: el motor de internet

```kotlin
// commonMain — qué existe
expect fun motorHttp(): HttpClientEngine

// androidMain — cómo se hace en Android
actual fun motorHttp(): HttpClientEngine = OkHttp.create()

// iosMain — cómo se hace en iOS
actual fun motorHttp(): HttpClientEngine = Darwin.create()
```

El resto del código llama a `motorHttp()` sin saber en qué teléfono está.

---

## 5. Modelo de datos

Las 10 tablas de la base de datos (`data/local/Entidades.kt`). **PK** es la llave primaria (identifica
la fila), **FK** una llave foránea (apunta a otra tabla) y **UK** un valor que no se puede repetir.

```mermaid
erDiagram
    plan ||--o{ plan_ejercicio : "contiene"
    ejercicio ||--o{ plan_ejercicio : "se usa en"
    plan_ejercicio ||--o{ serie_plan : "tiene"
    sesion ||--o{ sesion_ejercicio : "contiene"
    ejercicio ||--o{ sesion_ejercicio : "se usa en"
    sesion_ejercicio ||--o{ serie_sesion : "tiene"
    plan ||..o{ sesion : "origen, sin FK"
    cuenta ||--o| usuario_actual : "sesion iniciada"
    cuenta ||--o{ plan : "es de"
    cuenta ||--o{ sesion : "es de"

    ejercicio {
        string id PK
        int orden
        string nombre
        string categoria
        string equipo
        string musculoPrimario
        string musculosSecundarios
        int seriesSugeridas
        int repeticionesSugeridas
        string imagenUrl "v2"
        string origen "v2, EJEMPLO o EXERCISEDB"
        string nombreBusqueda "v3"
    }
    plan {
        string id PK
        int orden
        string nombre
        string categoria
        string fecha
        string cuentaId FK "v4"
    }
    plan_ejercicio {
        string id PK
        string planId FK
        string ejercicioId FK
        int posicion
        int descansoSegundos
        string nota
    }
    serie_plan {
        string planEjercicioId PK, FK
        int id PK
        int posicion
        string tipo
        double pesoKg
        int repeticiones
    }
    sesion {
        string id PK
        string planId
        string nombrePlan
        long inicioMs
        long finMs
        string cuentaId FK "v4"
    }
    sesion_ejercicio {
        string id PK
        string sesionId FK
        string ejercicioId FK
        int posicion
        int descansoSegundos
        string nota
    }
    serie_sesion {
        string sesionEjercicioId PK, FK
        int id PK
        int posicion
        string tipo
        double pesoKg
        int repeticiones
        boolean completada
        int anteriorId
        string anteriorTipo
        double anteriorPesoKg
        int anteriorRepeticiones
    }
    cuenta {
        string id PK
        string nombre
        string correo UK
        string hashContrasena
        string fotoUrl
        string fechaNacimiento
        string unidadPeso
        int estaturaCm
        double pesoKg
        string meta
    }
    usuario_actual {
        int clave PK
        string usuarioId FK
    }
    sincronizacion_catalogo {
        int clave PK
        long ultimaDescargaMs
        string cursorPendiente
        boolean enProgreso
    }
```

Cómo leerlo:

- **Borrar en cascada.** Borrar un plan borra sus ejercicios y series. Lo mismo con una sesión.
- **El historial sobrevive.** `sesion` guarda el id del plan pero **sin llave foránea** (línea
  punteada): si borras el plan, tus entrenamientos y gráficas se conservan.
- **Tablas de una sola fila.** `usuario_actual` y `sincronizacion_catalogo` siempre tienen `clave = 0`.
- **Nada de salud.** No hay tabla para pasos ni ritmo cardiaco: se leen y se muestran, no se guardan.
- **Cada quien lo suyo.** `plan` y `sesion` tienen `cuentaId`. El catálogo (`ejercicio`) es de todos.

El dominio no conoce estas tablas. `data/local/Conversiones.kt` las traduce a los modelos (`Plan`,
`Ejercicio`...), y los esquemas de cada versión están en `shared/schemas/`.

---

## 6. Reglas de negocio nuevas

Se suman a las del [Avance 02](AVANCE-02.md#reglas-de-negocio). Todas están en `domain/`, salvo las de
la capa de datos que se indican.

| Regla | Dónde está | Probada en |
|---|---|---|
| Contraseña de 9 caracteres o más; nombre de 3 a 20; correo con formato válido | `ReglasCuenta` | `ReglasCuentaTest` |
| "Ana@Mail.com " y "ana@mail.com" son la misma cuenta | `ReglasCuenta.normalizarCorreo` | `ReglasCuentaTest` |
| Edad mínima de 18 años; estatura de 100 a 250 cm; peso de 30 a 300 kg | `ReglasPerfil` | `ReglasPerfilTest` |
| A dónde entra el usuario depende de su sesión y su cuestionario | `destinoPara` | `ReglasCuentaTest` |
| Correo inexistente y contraseña incorrecta dan el mismo error | `LocalCuentaRepository` (datos) | `LocalCuentaRepositoryTest` |
| Cada cuenta ve, edita y borra solo sus planes y su historial | `PlanDao`, `SesionDao` (datos) | `DatosPorCuentaTest` |
| La edad son los años cumplidos hoy | `edadEn` | `ReglasPerfilTest` |
| Los pesos se guardan en kg y se convierten sin perder precisión | `pesoEnUnidad`, `pesoAKg` | `UnidadesPesoTest` |
| Buscar sin distinguir mayúsculas ni acentos | `normalizarBusqueda` | `BusquedaTest` |
| El equipo "Otro" no tiene chip: solo aparece sin filtro | `TipoEquipo.filtrables` | — |
| Progreso del día = pasos / 8,000, con máximo de 100 % | `progresoDelDia` | `SaludTest` |
| Una métrica sin datos es "sin dato", nunca 0 | `ResumenSalud.aMetricas` | `SaludTest` |
| El catálogo se vuelve a descargar solo después de 7 días | `SincronizadorCatalogo` (datos) | `SincronizadorCatalogoTest` |

**Casos de uso**

| Nuevos (11) | Eliminados (2) |
|---|---|
| `ObtenerDestinoInicialUseCase`, `IngresarConCorreoUseCase`, `IngresarConGoogleUseCase`, `RegistrarCuentaUseCase`, `RestablecerContrasenaUseCase`, `GuardarPerfilFisicoUseCase`, `CerrarSesionUseCase`, `ObtenerEstadoCatalogoUseCase`, `ObtenerUnidadPesoUseCase`, `CambiarUnidadPesoUseCase`, `ObtenerActividadSaludUseCase` | `ObtenerActividadDiariaUseCase` y `ObtenerMetricasUseCase`, reemplazados por `ObtenerActividadSaludUseCase` |

---

## 7. Seguridad y privacidad

### Contraseñas con hash

Un **hash** es una transformación de un solo sentido: de la contraseña se obtiene el hash, pero del
hash no se puede calcular la contraseña. Al iniciar sesión se repite la operación y se comparan.

Lo que se guarda tiene esta forma (`data/local/seguridad/HashContrasenas.kt`):

```
pbkdf2-sha256$120000$<sal>$<hash>
```

- **PBKDF2-HMAC-SHA256 con 120,000 iteraciones.** Es lento a propósito: a quien robe la base de datos
  le cuesta mucho probar millones de contraseñas.
- **Sal aleatoria de 16 bytes.** Dos personas con la misma contraseña tienen hashes distintos.
- **Comparación en tiempo constante**, para que el tiempo de respuesta no dé pistas.
- **No se revela qué correos existen al iniciar sesión:** el error es el mismo en ambos casos.

### Datos solo en el dispositivo

- La app **no tiene servidor propio**. Cuentas, planes e historial están en la base de datos local.
- Lo único que sale a internet son las peticiones del catálogo y sus imágenes a ExerciseDB, que **no
  llevan datos personales**.
- **Sin copias de seguridad del sistema.** En Android, `allowBackup="false"` y
  `reglas_extraccion_datos.xml` excluyen todo de la nube y del cambio de teléfono. En iOS, la base está
  en una carpeta marcada para no ir a iCloud (sin probar aún en un iPhone). La contraparte: al
  desinstalar la app o cambiar de teléfono, los datos se pierden.
- **Cada cuenta ve solo lo suyo**, aunque varias personas usen el mismo teléfono.

### Datos de salud, solo lectura

- Se piden **4 permisos de lectura** y ninguno de escritura. Los de escritura solo existen en la
  versión debug, para la pantalla de datos de prueba.
- **No se guardan** en la base de datos y **no se envían** a ningún lado. El permiso se revisa antes
  de cada lectura.
- El Aviso de privacidad de la app lo explica, incluido cómo quitar el permiso.

### Límites conocidos

Es un proyecto escolar. Estos puntos habría que resolverlos antes de publicar la app:

- **Recuperar la contraseña no verifica la identidad.** Quien tenga el teléfono y sepa el correo puede
  cambiarla y entrar a la cuenta. Lo correcto es enviar un código, y para eso hace falta un servidor. No
  se agregó una pregunta de seguridad porque daría una falsa confianza; la pantalla lo avisa.
- **La base de datos no está cifrada.** Solo la contraseña está protegida.
- **Los datos de salud son del teléfono.** Con el permiso dado, cualquier cuenta que entre los ve.

---

## 8. Cómo se cumple cada criterio de evaluación

### Vistas
- **8 pantallas nuevas**: 7 a partir de los diseños de cuenta y cuestionario, y editar el perfil. 18 en
  total.
- Piezas reutilizables nuevas: campos de cuenta, rueda de selección, indicador de pasos, píldoras
  (`components/Formularios.kt`, `SelectorRueda`), buscador (`BuscadorEjercicios`) y la tarjeta de
  salud con sus estados (`TarjetaActividadSalud`).
- **64 vistas previas** (`@Preview`), incluida una galería en `presentation/previews/`.
- Cada situación tiene su vista: cargando, vacío, sin resultados, sin conexión, sin permiso y error.

### Capas
- El flujo sigue siendo Pantalla → ViewModel → Caso de uso → Repositorio.
- **La prueba de que las capas funcionan:** se cambió el origen de *todos* los datos (de memoria a
  Room, ExerciseDB y Health Connect/HealthKit) detrás de las mismas pantallas.
- Las tablas de Room y el JSON de la API no salen de `data/`; el dominio sigue siendo Kotlin puro.

### Modelo de negocio
- Entidades nuevas: cuentas, perfil físico, filtros del catálogo y resumen de salud.
- Reglas nuevas explícitas ([sección 6](#6-reglas-de-negocio-nuevas)), la mayoría con pruebas.
- Modelo de datos relacional de 10 tablas ([sección 5](#5-modelo-de-datos)).

### Multiplataforma
- **10 declaraciones `expect`** con su versión para Android y para iOS
  ([sección 4](#4-multiplataforma-código-específico-de-cada-plataforma)), de uso real: base de datos,
  criptografía, internet, imágenes y salud.
- `Platform` sigue visible en Perfil como ejemplo sencillo ("Ejecutando en Android ...").
- El código de iOS **compila desde Windows**, y GitHub Actions genera la app para probarla **sin Mac**
  ([sección 11](#11-cómo-probar-en-ios)).

### Funcionalidad
- Crear una cuenta, entrar, salir y encontrar todo igual al volver.
- Buscar entre 1,500 ejercicios, con o sin internet, y usarlos en un plan.
- Entrenar en kg o lb y ver el progreso calculado del historial guardado.
- Ver la actividad real del día, con control total del permiso.

---

## 9. Pruebas y verificación

### Pruebas automáticas (140, todas pasan)

```bash
./gradlew :shared:testAndroidHostTest
```

Corren en la computadora, **sin emulador y sin internet**. El reporte queda en
`shared/build/reports/tests/testAndroidHostTest/index.html`. También corren solas en GitHub Actions, en
cada Pull Request y en cada push a `main` (`.github/workflows/ci.yml`).

| Tipo | Pruebas | Clases |
|---|---|---|
| **Dominio** | 53 | `EdicionPlanTest` (11), `SaludTest` (8), `SesionEntrenamientoTest` (7), `EstadisticasTest` (6), `ReglasPerfilTest` (7), `ReglasCuentaTest` (6), `BusquedaTest` (4), `UnidadesPesoTest` (4) |
| **Repositorios y base de datos** | 32 | `LocalCuentaRepositoryTest` (8), `BusquedaCatalogoTest` (6), `DatosPorCuentaTest` (6), `LocalPlanRepositoryTest` (5), `UnidadPesoTest` (3), `LocalSesionRepositoryTest` (2), `PersistenciaTest` (2) |
| **Red** | 25 | `MapeoExerciseDbTest` (9), `SincronizadorCatalogoTest` (9), `ClienteExerciseDbTest` (7) |
| **Utilidades de presentación** | 8 | `FormatoTest` (5), `FechasTest` (2), `NumeracionSeriesTest` (1) |
| **ViewModels** | 10 | `DashboardViewModelTest` (6), `EditarPerfilViewModelTest` (4) |
| **Seguridad** | 5 | `HashContrasenasTest` (5) |
| **Migraciones** | 7 | `MigracionTest` (7): desde bases v1, v2 y v3 reales. Las de v3 comparan los conteos de cada tabla antes y después |

Cómo se prueba sin teléfono ni internet:
- **Robolectric** simula Android en la computadora, para poder abrir la base de datos.
- **MockEngine** (de Ktor) simula el servidor, con JSON copiado de respuestas reales. Así se prueban
  también los errores: sin conexión, 500, 429 y respuesta inválida.

### Verificación realizada

| Qué | Resultado |
|---|---|
| `:androidApp:assembleDebug` y `assembleRelease` | Compilan |
| Migración v3 → v4 en el emulador, sobre una app ya usada | Mismo número de filas en todas las tablas y ninguna referencia rota. La cuenta demo conservó sus planes y una cuenta nueva no los ve |
| Manifest de release | Sin copias de seguridad, sin pantalla de datos de prueba y sin permisos de escritura |
| `:shared:compileKotlinIosArm64` y `compileKotlinIosSimulatorArm64` | Compilan desde Windows |
| Emulador con Android 15 | Se recorrieron: sesión que se conserva, migraciones v1→v2→v3 sobre una app ya instalada, descarga de los 1,500 ejercicios, modo avión, búsqueda, kg/lb, y salud con permiso, rechazado y sin datos |

**No se ha probado:** la app en ejecución en iOS, y Health Connect en Android 9 a 13 (donde es una app
aparte).

---

## 10. Guía de demo paso a paso

### 10.1 Preparación

Necesitas un emulador o teléfono con **Android 14 o superior** (Health Connect ya viene incluido) e
**internet la primera vez**.

1. Instala la versión **debug** (la release no tiene la pantalla de datos de prueba):
   ```bash
   ./gradlew :androidApp:installDebug
   ```
2. Abre Velok e inicia sesión con la **cuenta demo**, que ya tiene el cuestionario completo:

   | Correo | Contraseña |
   |---|---|
   | `checo@velok.app` | `velok2026` |

3. Entra a la pestaña **Ejercicio** y espera de 1 a 2 minutos a que se descargue el catálogo. Hazlo
   **antes** de presentar.
4. Inserta los datos de salud de prueba:
   ```bash
   adb shell am start -n com.velok.app/.depuracion.DatosPruebaSaludActivity
   ```
   Toca **Insertar datos de prueba de hoy**. La primera vez Health Connect pide permiso de
   **escritura** (solo para esta pantalla): activa **Permitir todo** (*Allow all*) y toca **Permitir**
   (*Allow*). Debe decir "Listo: N registros insertados".
5. Regresa a Velok. **No toques todavía "Conectar datos de salud"**: es parte de la demo.

> Si `adb` no se reconoce como comando, está en la carpeta `platform-tools` del SDK de Android. En
> Windows: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`.

### 10.2 Recorrido sugerido

| # | Qué hacer | Qué mencionar |
|---|---|---|
| 1 | **Inicio:** muestra la tarjeta sin datos y toca **Conectar datos de salud** → **Permitir todo** → **Permitir** | Solo pide 4 permisos de lectura. Los números aparecen al aceptar |
| 2 | **Ejercicio:** busca `bench`, toca el chip **Barra** y después borra el texto y busca `triceps` | Busca en la base de datos; entiende músculos en español |
| 3 | Abre un ejercicio | GIF animado, músculos y la fuente "ExerciseDB" |
| 4 | **Perfil:** muestra "Mis datos" y cambia la unidad a **lb** | El peso cambia al instante; se guarda en kg y solo cambia lo que se muestra. Abajo se ve el ejemplo de `expect/actual` |
| 5 | **Planes → Set del Miércoles → ▶:** marca una serie, cambia un peso y toca **Terminar entrenamiento** | Todo en libras: columna, ANTERIOR y volumen |
| 6 | **Actividad:** tarjeta Resumen | El entrenamiento recién terminado ya cuenta |
| 7 | **Cierra la app por completo y ábrela** | Entra directo y todo sigue ahí: Room y sesión guardada |
| 8 | **Modo avión** y vuelve a Ejercicio | El catálogo sigue funcionando: "primero local" |
| 9 | **Perfil → Cerrar sesión**; abre **Registro** | Errores de validación y textos legales |
| 10 | Registra una cuenta nueva | Cuestionario de 5 pasos; prueba una edad menor de 18. La cuenta empieza vacía: no ve los planes de Checo |

### 10.3 Reiniciar la demo

| Quiero... | Cómo |
|---|---|
| Que vuelva a salir **Conectar datos de salud** | En los ajustes de Android, busca **Health Connect** → **Permisos de apps** → **Velok** → quita los permisos |
| Borrar los datos de salud de prueba | Abre otra vez la pantalla de datos de prueba y toca **Borrar los datos de prueba de hoy** |
| Empezar **todo** de cero | Borra primero los datos de salud de prueba. Después: `adb uninstall com.velok.app` y `./gradlew :androidApp:installDebug` |

> **Evita reiniciar todo muchas veces seguidas:** cada vez se descarga el catálogo completo (60
> peticiones) y la API gratuita tiene límites. Para ensayar, basta con quitar los permisos.

> **Si "Intentar de nuevo" no abre nada:** Android deja de mostrar el diálogo después de rechazarlo
> varias veces. Usa el botón **Abrir ajustes de Health Connect** de la misma tarjeta.

---

## 11. Cómo probar en iOS

### 11.1 Sin Mac: GitHub Actions y Appetize

Compilar una app de iOS exige una Mac con Xcode. Como no tenemos, la compila una Mac de GitHub (gratis
por ser un repositorio público) y la probamos en el navegador con [Appetize](https://appetize.io).

El flujo está en `.github/workflows/ci.yml` y se ejecuta en cada push a `main` y en cada Pull Request:

| Trabajo | Computadora | Qué hace |
|---|---|---|
| **Android** | Linux | Corre las pruebas y compila la versión debug |
| **iOS (simulador)** | Mac | Compila la app, genera el `.zip` para Appetize, la abre en un simulador y toma una captura |

1. En GitHub, abre la pestaña **Actions** → **CI** → la ejecución más reciente.
2. Espera a que termine. Abajo está el **resumen de iOS**: si compiló, si incluye HealthKit y si
   arrancó.
3. En **Artifacts**, descarga `Velok-iOS-simulador.zip` (hay que haber iniciado sesión en GitHub). **No
   lo descomprimas.** `Velok-iOS-captura.png` es la captura.
4. Entra a [appetize.io/upload](https://appetize.io/upload) y sube el `.zip`.
5. Elige un dispositivo con **iOS 18.2 o superior** (por ejemplo, iPhone 16 Pro con iOS 26) e inicia la
   sesión.

> **El plan gratuito de Appetize limita los minutos.** Revisa la captura antes de gastar una sesión.

Cómo se resolvió sin cuenta de desarrollador de Apple:
- **Firma local** (identidad `-`): sirve para el simulador, no para instalar en un iPhone.
- **HealthKit:** el permiso está en `iosApp/Configuration/Velok.entitlements`, indicado desde
  `Config.xcconfig`, y su explicación en `Info.plist`. Un simulador nuevo no tiene datos de salud, así
  que lo normal es ver "--".

### 11.2 Con una Mac

**Requisitos:** Mac con procesador Apple (M1 o posterior), Xcode (26.4 es la versión que indica nuestra
versión de Kotlin) y un simulador o iPhone con iOS 18.2 o superior.

1. Si al compilar dice `gradlew: Permission denied`, ejecuta `chmod +x gradlew`.
2. Abre `iosApp/iosApp.xcodeproj` en Xcode. HealthKit ya está configurado.
3. Solo para un iPhone físico: en el target **iosApp** → **Signing & Capabilities** elige tu **Team**, y
   pon tu `TEAM_ID` en `iosApp/Configuration/Config.xcconfig`.
4. Presiona **Run**. Xcode compila el código compartido con Gradle automáticamente.
5. Para tener datos en el simulador, abre la app **Salud** y agrega pasos a mano. Después, en Velok:
   **Conectar datos de salud** → **Activar todo** → **Permitir**.

**Qué esperar distinto en iOS:** los GIF se ven fijos, no hay botón para abrir ajustes de salud y, si
se rechaza el permiso, la tarjeta muestra "--" en lugar de un mensaje (Apple no le dice a la app si el
usuario rechazó).

---

## 12. Decisiones técnicas

| Decisión | Por qué |
|---|---|
| **Room en vez de SQLDelight** | Es la opción de Google, funciona en Android e iOS y sabe migrar. Antes de elegirla se comprobó que compilara con nuestras versiones. |
| **SQLite incluido en la app** (`sqlite-bundled`) | Android e iOS usan exactamente la misma versión de SQLite. |
| **PBKDF2 con las funciones de cada sistema** | No agrega librerías y no hay que programar criptografía a mano. |
| **120,000 iteraciones** | OWASP recomienda 600,000 para servidores. Se eligió un valor menor para que entrar no se sienta lento en un teléfono; cada hash guarda sus iteraciones, así que se puede subir después. |
| **"Primero local"** | La app es rápida y funciona sin internet. La red solo *llena* la base de datos. |
| **1 s entre páginas y sin reintentos** | La API es gratuita y sus límites no están publicados. |
| **Nombres de ejercicios en inglés** | Traducir 1,500 nombres automáticamente daría errores, y así coinciden con el GIF. |
| **Equipo "Otro" sin chip** | La API tiene 30 equipos y el diseño 4 chips. Se agrupan sin cambiar el diseño. |
| **Guardar con `Upsert` y no `REPLACE`** | `REPLACE` borra la fila antes de escribirla, y eso chocaría con los planes que usan ese ejercicio. |
| **Columna `nombreBusqueda`** | SQLite no sabe ignorar acentos; se guarda el nombre ya normalizado. |
| **Filtrar por cuenta en SQL**, con la tabla `usuario_actual` | Las pantallas y el dominio no cambian, y es imposible olvidar el filtro en un ViewModel. |
| **Cuenta nueva vacía** | Los planes de ejemplo son de la cuenta demo; copiarlos llenaría las gráficas de entrenamientos que la persona no hizo. |
| **Guardar siempre en kg** | Una sola unidad en los datos evita errores al comparar o sumar. |
| **Solo calorías activas** | Las totales incluyen las que el cuerpo gasta en reposo, y no reflejan el ejercicio. Además, es un permiso menos. |
| **`minSdk` de 24 a 26** | Lo exige la librería de Health Connect. |
| **Datos de prueba en `src/debug`** | Al estar en esa carpeta es imposible que lleguen a la versión release. |

### Librerías nuevas

| Librería | Versión | Para qué |
|---|---|---|
| Room | 2.8.5 | Base de datos |
| sqlite-bundled | 2.6.2 | SQLite incluido en la app |
| KSP | 2.3.14 | Genera el código de Room al compilar |
| Ktor | 3.6.1 | Peticiones a internet |
| kotlinx-serialization-json | 1.11.0 | Leer el JSON de la API |
| coil-network-ktor3 y coil-gif | 3.6.3 | Imágenes de internet y GIF |
| Health Connect | 1.1.0 | Datos de salud en Android |
| navigationevent-compose | 1.1.0 | "Atrás" dentro del cuestionario |
| Robolectric, androidx.test:core, coroutines-test, ktor-client-mock | 4.18.1, 1.7.0, 1.10.2, 3.6.1 | Solo para pruebas |

---

## 13. Pendientes y siguientes pasos

### Resueltos del Avance 02
- [x] **Persistencia** de planes e historial.
- [x] **API de ExerciseDB** para el catálogo (no necesitó clave).
- [x] **Health Connect / HealthKit** para la actividad diaria.
- [x] **Pruebas con repositorios falsos** y `kotlinx-coroutines-test`.
- [x] **README** actualizado.
- [ ] **Imágenes reales (parcial):** los ejercicios de ExerciseDB ya las tienen; las categorías y los
      21 ejercicios de ejemplo siguen con imágenes provisionales.
- [ ] **Pruebas de ViewModels (parcial):** 2 de 17 (`DashboardViewModel` y
      `EditarPerfilViewModel`).

### Seguridad y privacidad (antes de publicar)
- [ ] **Verificar la identidad al recuperar la contraseña** y **cifrar la base de datos**: ver
      [Límites conocidos](#límites-conocidos).
- [ ] **Términos de ExerciseDB.** No encontramos condiciones claras de uso; hay que confirmarlas.

### Funcionalidad
- [ ] **Google real.** Hoy el botón es una simulación.
- [ ] **Entrenamiento en curso:** si la app se cierra antes de "Terminar", se pierde.
- [ ] **Completar el perfil:** falta cambiar el nombre, poner foto y borrar la cuenta desde la app.
- [ ] **Instrucciones de los ejercicios.** La API las manda, pero no se guardan ni se muestran.
- [ ] **Imagen sin internet:** un GIF que no se ha visto antes muestra un cuadro oscuro.
- [ ] **Notificaciones:** la campana siempre tiene el punto rojo y no hace nada.
- [ ] **Borrar una serie** en el editor y en el entrenamiento.

### Multiplataforma y calidad
- [x] **Integración continua:** pruebas y compilación de Android e iOS en cada Pull Request.
- [ ] **Recorrer la app en iOS** con Appetize ([sección 11](#11-cómo-probar-en-ios)).
- [ ] **Probar en Android 9 a 13**, donde Health Connect se instala aparte.
- [ ] **Pruebas de interfaz.**
- [ ] **Simulador en Mac con Intel** (`iosX64`).

### Diseño y mantenimiento
- [x] **Ícono propio de la app.**
- [ ] **Siluetas del cuerpo** y **logo en mejor resolución**: pedirlos al equipo de diseño.
- [ ] **Limpiar el catálogo de versiones:** 5 librerías declaradas que no se usan (`kotlin-testJunit`,
      `androidx-core-ktx`, `androidx-testExt-junit`, `androidx-espresso-core`, `androidx-appcompat`).
- [ ] **Material 3 estable**, cuando salga una versión compatible.
