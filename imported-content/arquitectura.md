# ARQUITECTURA

## Estado del proyecto

* **Fase actual:** Fases 0-4 completas. La rama `deploy/railway` prepara el despliegue del backend en Railway (Fase 9) con Dockerfile, fat jar y configuración de URL por build.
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
* **Tiempos y zonas horarias:** el servidor calcula y guarda todo en UTC. Los DTOs envían instantes ISO-8601 con sufijo `Z` (`creadoEn`, `confirmadoEn`, `confirmacionExpiraEn`, `limiteRecogida`, `entregadoEn`, `horaRecogida`, `restringidoHasta`, `vigenteHasta`). La app interpreta esos instantes como UTC, muestra las fechas en la zona del dispositivo y usa `confirmacionExpiraEn` (calculado con `CONFIRMACION_MINUTOS`) para la cuenta regresiva. No depende de la zona horaria del servidor.
* **Despliegue:** `Dockerfile` multi-etapa en la raíz del repo (JDK 21 para construir, JRE 21 para ejecutar). Build con `./gradlew :server:buildFatJar -PserverOnly=true`; arranque con `java -jar server-all.jar`. El servidor escucha en `0.0.0.0:$PORT` (default 8080) y `/health` responde sin autenticación. Ver `docs/DESPLIEGUE.md`.
* **Cierre de sesión:** limpia token y datos de usuario/pedidos de Room y DataStore (`clearSession()` conserva la preferencia de notificaciones del dispositivo).

## Flujo offline-first

* **Ruta de datos:** UI (Compose) -> `ComedorViewModel` -> `ComedorRepository` -> Room (fuente local) / `ApiService` (Ktor).
* **Lectura:** la UI observa StateFlow/Flow expuestos por el ViewModel; el ViewModel observa DAOs de Room a través del repositorio. La pantalla nunca depende de una respuesta HTTP directa para renderizar datos.
* **Refresco:** al entrar/recargar, el ViewModel pide `refrescarMenu()/refrescarPedidos()/refrescarUsuario()`. El repositorio llama a la API, guarda el resultado en Room (REPLACE/transacción) y la UI se actualiza sola por Flow.
* **Sin conexión:** si la API falla por red, el repositorio devuelve `SyncResult.SinConexion` y el ViewModel muestra un aviso discreto; los datos previos siguen en Room y la UI los muestra.
* **Escrituras:** crear/confirmar/cancelar pedido son operaciones online (no se encolan). Si no hay conexión, `ApiService` lanza error de red y la UI muestra mensaje claro; si tienen éxito, se refresca Room.
* **Sesión:** token en DataStore (cifrado en Android) + caché en memoria; al cerrar sesión se borra token y se limpian tablas locales de usuario/pedidos.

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
  * `ui/components/QrCode.kt`: QR generado en la app (ZXing, expect/actual).
  * `ui/`: `ComedorViewModel`, tema cálido Material 3, componentes de estado y pantallas `auth`, `menu`, `producto`, `carrito`, `pedido`, `historial`, `cuenta`, `main`.
* `composeApp/src/androidMain/` y `desktopMain/`: implementaciones `actual` de plataforma y launchers.
* `androidApp/`: `ComedorApplication` (inicializa contexto + Koin), `MainActivity`, manifest, recursos y `BuildConfig.API_BASE_URL` por tipo de build.

## Visión general

Monorepo con 4 módulos Gradle:

* `shared`: modelos/DTOs y enums compartidos entre backend y app.
* `server`: API REST Ktor + MySQL (Exposed) + lógica de negocio.
* `composeApp`: app Kotlin Multiplatform + Compose Multiplatform.
* `androidApp`: aplicación Android que consume `composeApp`.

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
* `composeApp/src/commonMain/kotlin/comedorapp/`
  * `App.kt` + `ui/`: UI Compose y estado de la app.
  * `data/remote`, `data/repository`: cliente Ktor y repositorio.
  * `data/local`: Room KMP.
  * `platform/`: contratos `expect` de token y HTTP; en Fase 6 se suman cámara/QR, GPS y push.
* `androidApp/`: app Android (launcher). Contiene `AndroidManifest.xml`, recursos, `BuildConfig` y el `Application`.
* `Dockerfile` y `.dockerignore`: build multi-etapa del backend para Railway.
* `docs/`: documentación técnica, API, despliegue y guion de demo.

## Flujo de un pedido

{% stepper %}
{% step %}
## Inicio de sesión y consulta de menú

Estudiante inicia sesión (JWT) y consulta menú (`GET /productos`).
{% endstep %}

{% step %}
## Creación del pedido

Crea pedido (`POST /pedidos`) -> estado `PENDIENTE_CONFIRMACION`.
{% endstep %}

{% step %}
## Confirmación del estudiante

Backend envía push "¿Vas por él?" (FCM). El estudiante confirma (`POST /pedidos/{id}/confirmar`).
{% endstep %}

{% step %}
## Preparación del pedido

Empleado ve pedido y avanza estados: `EN_PREPARACION` -> `LISTO`.
{% endstep %}

{% step %}
## Límite de recogida

Al estar `LISTO` se define `limite_recogida`; backend notifica y programa expiración.
{% endstep %}

{% step %}
## Entrega

Estudiante llega y muestra QR / pulsa "Ya llegué" (GPS). Empleado escanea QR y marca `ENTREGADO`.
{% endstep %}

{% step %}
## Pedido no recogido

Si no se recoge a tiempo, job marca `NO_RECOGIDO` y registra incumplimiento (afecta reputación).
{% endstep %}
{% endstepper %}

## Decisiones técnicas

* **MySQL + Exposed + HikariCP**: cumple stack requerido y permite migrar fácil a Railway.
* **Esquema por código (`SchemaUtils.create`)**: simple para examen; en producción se recomendaría migraciones.
* **Seed idempotente**: facilita pruebas locales repetibles.
* **H2 en tests**: valida esquema/seed sin depender de MySQL instalado.
* **`shared` como KMP**: expone targets Android y JVM; los DTOs los consumen servidor y app.
* **`composeApp` con targets Android + Desktop**: la misma UI/lógica corre en ambos; `androidApp` es el launcher Android delgado para evitar mezclar el plugin de aplicación con KMP en un solo módulo.
* **Build `serverOnly` para Docker:** `-PserverOnly=true` hace que `settings.gradle.kts` no incluya `composeApp`/`androidApp` y que `shared` no aplique el plugin Android. Así `:server` se compila sin Android SDK; el build normal de Android Studio conserva los módulos Android.
* **Tiempo en UTC:** las columnas `datetime` guardan hora UTC "de pared"; al serializar se agrega `Z`. El cliente muestra en su zona local y el servidor calcula `confirmacionExpiraEn`/`limiteRecogida`. Los jobs comparan siempre contra `ahoraUtc()`.
* **Fat jar + JRE 21:** el Dockerfile construye `server-all.jar` con `buildFatJar` y lo ejecuta con `java -jar`, escuchando en `0.0.0.0` y `PORT`.

## Nota de entorno

* Versiones actuales en el repo (`gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.13.2`, Gradle `8.14.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Room `2.7.1`, KSP `2.1.10-1.0.31`, Navigation Compose (JetBrains) `2.8.0-alpha10`, etc. Estas fueron elegidas como base del proyecto existente; **debes verificar compatibilidad con Android Studio Panda 4** al abrir el proyecto (Sync). Si Panda 4 exige otra combinación, actualizar aquí y en `libs.versions.toml` en la fase correspondiente, registrando el motivo.
* **Decisión API 37:** se compila contra API 36.1 y se ejecuta en emulador API 37. Apuntar `targetSdk = 37` requeriría AGP 9.5 + Gradle 9.6 + Kotlin 2.2+, un salto demasiado grande para esta fase; se documenta y se mantiene AGP 8.13.2.
* Requisito manual Firebase: colocar `composeApp/google-services.json` (no versionado). Backend usa FCM HTTP v1 con credencial desde `FCM_SERVICE_ACCOUNT_JSON` (variable de entorno), proyecto `cafeteriautp-64e96`.

## Pendientes próximos

* Despliegue: completar el servicio en Railway y definir `baseUrlRelease` con la URL final.
* Fase 5: push FCM real y confirmación "Voy por él" desde notificación (hoy la confirmación existe en pantalla Pedido).
* Fase 6: sensores (cámara QR real para empleado, GPS "Ya llegué") y modo empleado.
* Fase 7: chat, reseñas y asistente IA.
* Endurecer cifrado de token en Desktop (hoy solo Android usa Keystore; Desktop es entorno de pruebas).
