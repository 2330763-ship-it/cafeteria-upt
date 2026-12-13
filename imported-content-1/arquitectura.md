# ARQUITECTURA

## Estado del proyecto

* **Fase actual:** Fases 0-5 completas. La rama `fase-5/push` agrega notificaciones push con Firebase Cloud Messaging (backend HTTP v1 + Android). La preparación de despliegue en Railway (Fase 9) ya incluye Dockerfile, fat jar y configuración de URL por build.
* **Módulos Gradle:** `shared` (DTOs/enums), `server` (Ktor + MySQL), `composeApp` (UI/lógica KMP), `androidApp` (launcher Android que depende de `composeApp`).
* **Plataformas de la app:** Android (objetivo principal) y Desktop JVM (pruebas rápidas). El target Android de `composeApp` es una librería; `androidApp` es el único módulo de aplicación Android.
* **Versiones clave:** Kotlin 2.1.10, AGP 8.13.2, Gradle 8.14.3, Compose Multiplatform 1.7.3, Ktor 3.1.1, Koin 4.0.2, Room 2.7.1.
* **SDK Android:** compileSdk = 36 (+ minor 36.1), targetSdk = 36, minSdk = 26, buildToolsVersion = 36.1.0.
* **API:** la app consume los endpoints reales de `docs/API.md`. `BASE_URL` se inyecta por build:
  * debug: `baseUrlDebug` (propiedad Gradle o `local.properties`), por defecto `http://10.0.2.2:8080`.
  * release: `baseUrlRelease` (propiedad Gradle o `local.properties`), con URL HTTPS de respaldo.
* **Sesión:** JWT en `Authorization: Bearer`. El token se guarda en DataStore (`UserPreferences`) y se migra automáticamente desde el SharedPreferences legacy (`comedorapp_prefs/jwt_token`). En Android se cifra en reposo con Android Keystore (AES/GCM); en Desktop se guarda sin cifrado de hardware (limitación aceptada para entorno de pruebas).
* **Catálogo real (Parte A):** menú "Colonial UPT" sembrado en BD (10 categorías, 69 productos, 2 promociones; no se inventaron productos). Cada producto incluye `tiempoPreparacion` (INMEDIATO, DE\_5\_A\_15, DE\_10\_A\_25) en tabla, DTO compartido y endpoints; la app muestra etiqueta de color y calcula "Tiempo estimado de preparación" (máximo del pedido/carrito). Imágenes vacías; la app usa ícono por categoría como placeholder. Los productos empaquetados conservan la regla de flujo existente.
* **Persistencia local (Fase 4):** Room KMP (`ComedorDatabase`, versión 2) + KSP + BundledSQLiteDriver, con entidades `UsuarioEntity`, `CategoriaEntity`, `ProductoEntity`, `PromocionEntity`, `PedidoEntity`, `PedidoProductoEntity` y DAOs `UsuarioDao`, `ProductoDao`, `PedidoDao`. `ProductoEntity` incluye `tiempoPreparacion`; `PedidoEntity` incluye `confirmacionExpiraEn` (UTC). Soporte principal Android; Desktop compila con el mismo esquema Room/SQLite empaquetado.
* **Offline-first:** la UI lee siempre de Room (Flow); el repositorio refresca desde API cuando hay conexión y actualiza Room. Menú/categorías/promos/historial quedan visibles sin internet con aviso discreto "sin conexión / datos guardados". Las acciones de escritura (crear/confirmar/cancelar pedido) requieren conexión y muestran mensaje claro si fallan por red.
* **Pantalla Pedido (Fase 4):** línea de tiempo de estados, QR generado en la app (ZXing), cuenta regresiva de confirmación y de límite de recogida cuando está LISTO, botón "Voy por él" solo cuando corresponde. Polling cada 5 s mientras la pantalla está abierta; se detiene al salir.
* **Notificaciones push (Fase 5):** backend con FCM HTTP v1 (OAuth2 firmado con la cuenta de servicio, sin dependencias extra de Google) y app Android con `firebase-messaging`. El backend envía push al crear el pedido (estudiante), al confirmarlo (empleados), al pasar a `LISTO`, 5 minutos antes del límite de recogida, al quedar `NO_RECOGIDO` y al cancelarse por expiración de confirmación. La deduplicación usa la tabla `notificaciones_enviadas` (`pedido_id` + `tipo`). Los envíos corren en segundo plano y un fallo de FCM nunca bloquea la respuesta del pedido; si FCM no está configurado, el servidor opera sin push. Los tokens inválidos (`UNREGISTERED`/`INVALID_ARGUMENT`) se eliminan de `dispositivos`.
* **Push en la app:** `PushManager` (expect/actual) obtiene y renueva el token FCM, solicita `POST_NOTIFICATIONS` en Android 13+ con explicación breve y respeta el interruptor de `UserPreferences.notificacionesActivas`. Al activarlo se registra el token (`POST /dispositivos`); al desactivarlo o cerrar sesión se elimina (`DELETE /dispositivos`). El canal Android "Pedidos" es de importancia alta; al tocar la notificación se abre la pestaña Pedido (`PushRouter`). En Desktop el push es inerte.
* **Tiempos y zonas horarias:** el servidor calcula y guarda todo en UTC. Los DTOs envían instantes ISO-8601 con sufijo `Z` (`creadoEn`, `confirmadoEn`, `confirmacionExpiraEn`, `limiteRecogida`, `entregadoEn`, `horaRecogida`, `restringidoHasta`, `vigenteHasta`). La app interpreta esos instantes como UTC, muestra las fechas en la zona del dispositivo y usa `confirmacionExpiraEn` (calculado con `CONFIRMACION_MINUTOS`) para la cuenta regresiva. No depende de la zona horaria del servidor.
* **Despliegue:** `Dockerfile` multi-etapa en la raíz del repo (JDK 21 para construir, JRE 21 para ejecutar). Build con `./gradlew :server:buildFatJar -PserverOnly=true`; arranque con `java -jar server-all.jar`. El servidor escucha en `0.0.0.0:$PORT` (default 8080) y `/health` responde sin autenticación. Ver `docs/DESPLIEGUE.md`.
* **Cierre de sesión:** elimina el token FCM del backend (`DELETE /dispositivos`) antes de borrar el JWT y limpia usuario/pedidos de Room y DataStore (`clearSession()` conserva la preferencia de notificaciones del dispositivo).

## Visión general

Monorepo con 4 módulos Gradle:

* `shared`: modelos/DTOs y enums compartidos entre backend y app.
* `server`: API REST Ktor + MySQL (Exposed) + lógica de negocio.
* `composeApp`: app Kotlin Multiplatform + Compose Multiplatform.
* `androidApp`: aplicación Android que consume `composeApp`.

## Flujo offline-first

### Ruta de datos

UI (Compose) -> `ComedorViewModel` -> `ComedorRepository` -> Room (fuente local) / `ApiService` (Ktor).

### Lectura

La UI observa StateFlow/Flow expuestos por el ViewModel; el ViewModel observa DAOs de Room a través del repositorio. La pantalla nunca depende de una respuesta HTTP directa para renderizar datos.

### Refresco

Al entrar o recargar, el ViewModel pide `refrescarMenu()/refrescarPedidos()/refrescarUsuario()`. El repositorio llama a la API, guarda el resultado en Room (REPLACE/transacción) y la UI se actualiza sola por Flow.

### Sin conexión

Si la API falla por red, el repositorio devuelve `SyncResult.SinConexion` y el ViewModel muestra un aviso discreto; los datos previos siguen en Room y la UI los muestra.

### Escrituras

Crear, confirmar y cancelar pedido son operaciones online; no se encolan. Si no hay conexión, `ApiService` lanza error de red y la UI muestra mensaje claro; si tienen éxito, se refresca Room.

### Sesión

Token en DataStore, cifrado en Android, más caché en memoria. Al cerrar sesión se borra token y se limpian tablas locales de usuario/pedidos.

## Estructura de la app

* `composeApp/src/commonMain/kotlin/comedorapp/`
  * `App.kt`: entrada común; decide entre splash, login y app autenticada.
  * `di/AppModule.kt`: módulo Koin (`appModule`) e `initKoin(baseUrl)`.
  * `data/remote/`: `ApiService` (endpoints, Bearer, mapeo de errores HTTP a español) y `ApiException`.
  * `data/repository/ComedorRepository.kt`: único acceso a datos de la app.
  * `data/local/`: Room KMP (`ComedorDatabase`, entidades, DAOs, mappers, `DatabaseFactory`).
  * `data/preferences/`: `UserPreferences` (DataStore) + cifrado de token (`TokenCipher`) y migración desde SharedPreferences.
  * `models/`: `UiState`, `CartItem`, formateadores (moneda, fechas, etiquetas).
  * `platform/`: `expect/actual` de `TokenStore` y cliente HTTP (OkHttp).
  * `push/`: `PushManager` (expect/actual) y `PushRouter` (deep link de notificación a la pestaña Pedido).
  * `ui/components/QrCode.kt`: QR generado en la app (ZXing, expect/actual).
  * `ui/`: `ComedorViewModel`, tema cálido Material 3, componentes de estado y pantallas `auth`, `menu`, `producto`, `carrito`, `pedido`, `historial`, `cuenta`, `main`.
* `composeApp/src/androidMain/` y `desktopMain/`: implementaciones `actual` de plataforma y launchers. En Android, `push/PushManager.android.kt` usa FCM y `PushPermissionCoordinator` coordina el permiso con la Activity; en Desktop el push es inerte.
* `androidApp/`
  * `ComedorApplication`: inicializa contexto, canal "Pedidos" y Koin.
  * `MainActivity`: maneja el extra `pedidoId` de la notificación.
  * `ComedorFirebaseMessagingService`: token y mensajes en primer plano.
  * `NotificacionesPedidos`: canal y notificación.
  * Manifest, recursos y `BuildConfig.API_BASE_URL` por tipo de build.

## Estructura por carpeta

* `shared/src/commonMain/kotlin/comedorapp/shared/`
  * `Enums.kt`: `Rol`, `EstadoPedido`, `ReputacionEstado`.
  * `Dtos.kt`: contratos de request/response usados por la API y la app.
* `server/src/main/kotlin/comedorapp/server/`
  * `Application.kt`: punto de entrada, configuración Ktor (JSON, CORS, logs, status pages, rutas), puerto/host desde entorno.
  * `db/DatabaseFactory.kt`: configuración HikariCP/MySQL desde variables de entorno, creación de esquema.
  * `db/tables/Tables.kt`: definición Exposed de todas las tablas del modelo.
  * `db/Seed.kt`: datos de ejemplo (idempotente).
  * `services/TimeUtils.kt`: conversión/serialización UTC (`Z`) y parseo de fechas.
  * `routes/`, `services/`, `auth/`, `push/`, `ai/`: lógica de negocio y rutas.
  * `push/FcmClient.kt` + `push/FcmService.kt`: contrato de envío y cliente FCM HTTP v1 con OAuth2 (JWT RS256 firmado con la cuenta de servicio).
  * `push/NotificacionService.kt`: arma los mensajes, deduplica en `notificaciones_enviadas`, segmenta por rol y limpia tokens inválidos.
* `composeApp/src/commonMain/kotlin/comedorapp/`
  * `App.kt` + `ui/`: UI Compose y estado de la app.
  * `data/remote`, `data/repository`: cliente Ktor y repositorio.
  * `data/local`: Room KMP.
  * `push/`: `PushManager` (expect/actual) y `PushRouter`; en Fase 6 se suman cámara/QR y GPS.
* `androidApp/`: app Android (launcher). Contiene `AndroidManifest.xml`, recursos, `BuildConfig` y el `Application`.
* `Dockerfile` y `.dockerignore`: build multi-etapa del backend para Railway.
* `docs/`: documentación técnica, API, despliegue y guion de demo.

## Flujo de un pedido

{% stepper %}
{% step %}
## Inicio de sesión y consulta del menú

El estudiante inicia sesión mediante JWT y consulta el menú con `GET /productos`.
{% endstep %}

{% step %}
## Creación del pedido

El estudiante crea el pedido con `POST /pedidos`.

El pedido queda en estado `PENDIENTE_CONFIRMACION`. El backend registra `PEDIDO_CREADO` y envía al estudiante la notificación push:

> ¿Vas por él? Confirma en 5 minutos.
{% endstep %}

{% step %}
## Confirmación del estudiante

El estudiante confirma con `POST /pedidos/{id}/confirmar` desde la app o tocando la notificación.

El backend notifica a los empleados con `PEDIDO_CONFIRMADO`:

> Nuevo pedido #N
{% endstep %}

{% step %}
## Preparación

El empleado ve el pedido y avanza sus estados:

`EN_PREPARACION` -> `LISTO`
{% endstep %}

{% step %}
## Pedido listo y recordatorio

Al estar `LISTO`, se define `limiteRecogida`.

El backend envía `PEDIDO_LISTO`, programa la expiración y, cuando faltan ≤5 min, envía `RECORDATORIO_RECOGIDA` una sola vez.
{% endstep %}

{% step %}
## Recogida y entrega

El estudiante llega y muestra QR o pulsa "Ya llegué" mediante GPS.

El empleado escanea QR y marca el pedido como `ENTREGADO`.
{% endstep %}

{% step %}
## Pedidos no recogidos o no confirmados

Si no se recoge a tiempo, el job marca `NO_RECOGIDO`, registra incumplimiento y envía `PEDIDO_NO_RECOGIDO` con el efecto en reputación.

Si no confirma a tiempo, se cancela, registra incumplimiento y envía `PEDIDO_CANCELADO`.
{% endstep %}
{% endstepper %}

## Decisiones técnicas

* **MySQL + Exposed + HikariCP:** cumple stack requerido y permite migrar fácil a Railway.
* **Esquema por código (`SchemaUtils.create`):** simple para examen; en producción se recomendaría migraciones.
* **Seed idempotente:** facilita pruebas locales repetibles.
* **H2 en tests:** valida esquema/seed sin depender de MySQL instalado.
* **`shared` como KMP:** expone targets Android y JVM; los DTOs los consumen servidor y app.
* **`composeApp` con targets Android + Desktop:** la misma UI/lógica corre en ambos; `androidApp` es el launcher Android delgado para evitar mezclar el plugin de aplicación con KMP en un solo módulo.
* **Build `serverOnly` para Docker:** `-PserverOnly=true` hace que `settings.gradle.kts` no incluya `composeApp`/`androidApp` y que `shared` no aplique el plugin Android. Así `:server` se compila sin Android SDK; el build normal de Android Studio conserva los módulos Android.
* **Tiempo en UTC:** las columnas `datetime` guardan hora UTC "de pared"; al serializar se agrega `Z`. El cliente muestra en su zona local y el servidor calcula `confirmacionExpiraEn`/`limiteRecogida`. Los jobs comparan siempre contra `ahoraUtc()`.
* **Fat jar + JRE 21:** el Dockerfile construye `server-all.jar` con `buildFatJar` y lo ejecuta con `java -jar`, escuchando en `0.0.0.0` y `PORT`.
* **FCM HTTP v1 sin SDK de Google:** el backend firma el JWT RS256 con `java.security` y lo intercambia por un access token OAuth2; así evita agregar dependencias de Google Auth al servidor. La cuenta de servicio se lee de `FCM_SERVICE_ACCOUNT_JSON` (ruta local o JSON completo en Railway).
* **Push desacoplado del pedido:** `PedidoNotificaciones`/`SinNotificaciones` permiten probar la lógica con un `FcmClient` simulado y mantener el servidor operativo sin credenciales. Los envíos reales se lanzan en un `CoroutineScope` de fondo.
* **Deduplicación en BD:** `notificaciones_enviadas` (`pedido_id` + `tipo`, índice único) evita repetir avisos si un job o una transición se reintenta. No se modificaron columnas de tablas existentes ni se requiere `DB_RESET` para crear la tabla.
* **Google Services condicional:** el plugin de Android solo se aplica si existe `androidApp/google-services.json`; así el build no depende de un archivo git-ignored y `-PserverOnly=true` sigue compilando solo `shared` + `server`.

## Nota de entorno

### Fase 0, Android Studio Panda 4

Las versiones actuales en el repo (`gradle/libs.versions.toml`) son:

* Kotlin `2.1.10`
* AGP `8.13.2`
* Gradle `8.14.3`
* Compose Multiplatform `1.7.3`
* Ktor `3.1.1`
* Room `2.7.1`
* KSP `2.1.10-1.0.31`
* Navigation Compose (JetBrains) `2.8.0-alpha10`

Estas fueron elegidas como base del proyecto existente; **debes verificar compatibilidad con Android Studio Panda 4** al abrir el proyecto (Sync). Si Panda 4 exige otra combinación, actualizar aquí y en `libs.versions.toml` en la fase correspondiente, registrando el motivo.

### Decisión API 37

Se compila contra API 36.1 y se ejecuta en emulador API 37. Apuntar `targetSdk = 37` requeriría AGP 9.5 + Gradle 9.6 + Kotlin 2.2+, un salto demasiado grande para esta fase; se documenta y se mantiene AGP 8.13.2.

### Firebase

Requisito manual Firebase: proyecto `test-1d821707`.

Colocar `google-services.json` en `androidApp/google-services.json` (no versionado). El plugin se aplica solo si el archivo existe.

El backend usa FCM HTTP v1 con credencial desde `FCM_SERVICE_ACCOUNT_JSON` (ruta local o contenido JSON en Railway).

## Pendientes próximos

* Despliegue: completar el servicio en Railway y definir `baseUrlRelease` con la URL final.
* Fase 6: sensores (cámara QR real para empleado, GPS "Ya llegué") y modo empleado.
* Fase 7: chat, reseñas y asistente IA.
* Endurecer cifrado de token en Desktop (hoy solo Android usa Keystore; Desktop es entorno de pruebas).
