# Arquitectura - ComedorApp

## Estado del proyecto
- **Fase actual:** Fase 4 en curso (rama `fase-4/persistencia`). Fases 0-3 completas en `main`.
- **Módulos Gradle:** `shared` (DTOs/enums), `server` (Ktor + MySQL), `composeApp` (UI/lógica KMP), `androidApp` (launcher Android que depende de `composeApp`).
- **Plataformas de la app:** Android (objetivo principal) y Desktop JVM (pruebas rápidas). El target Android de `composeApp` es una librería; `androidApp` es el único módulo de aplicación Android.
- **Versiones clave:** Kotlin `2.1.10`, AGP `8.13.2`, Gradle `8.14.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Koin `4.0.2`.
- **SDK Android:** `compileSdk = 36` (+ minor `36.1`), `targetSdk = 36`, `minSdk = 26`, `buildToolsVersion = 36.1.0`. Verificado ejecutando en emulador API 37.
- **API:** la app consume los endpoints reales de `docs/API.md`; `BASE_URL` se inyecta por build (debug `http://10.0.2.2:8080`, release HTTPS de Railway).
- **Sesión:** JWT en `Authorization: Bearer`. Almacenamiento **temporal** del token (SharedPreferences en Android, memoria en Desktop); la migración a DataStore cifrado es de la Fase 4.
- **Catálogo real (Parte A):** menú "Colonial UPT" sembrado en BD (10 categorías, 69 productos, 2 promociones). Cada producto incluye `tiempoPreparacion` (`INMEDIATO`, `DE_5_A_15`, `DE_10_A_25`) en tabla, DTO compartido y endpoints; la app muestra etiqueta de color y calcula "Tiempo estimado de preparación" (máximo del pedido/carrito). Imágenes vacías; la app usa ícono por categoría como placeholder. Los productos empaquetados conservan la regla de flujo existente.
## Estructura de la app (Fase 3)
- `composeApp/src/commonMain/kotlin/comedorapp/`
  - `App.kt`: entrada común; decide entre splash, login y app autenticada.
  - `di/AppModule.kt`: módulo Koin (`appModule`) e `initKoin(baseUrl)`.
  - `data/remote/`: `ApiService` (endpoints, Bearer, mapeo de errores HTTP a español) y `ApiException`.
  - `data/repository/ComedorRepository.kt`: único acceso a datos de la app.
  - `models/`: `UiState`, `CartItem`, formateadores (moneda, fechas, etiquetas).
  - `platform/`: `expect/actual` de `TokenStore` y cliente HTTP (OkHttp).
  - `ui/`: `ComedorViewModel`, tema cálido Material 3, componentes de estado y pantallas `auth`, `menu`, `producto`, `carrito`, `pedido`, `historial`, `cuenta`, `main`.
- `composeApp/src/androidMain/` y `desktopMain/`: implementaciones `actual` de plataforma y launchers.
- `androidApp/`: `ComedorApplication` (inicializa contexto + Koin), `MainActivity`, manifest, recursos y `BuildConfig.API_BASE_URL` por tipo de build.

## Visión general
Monorepo con 4 módulos Gradle:
- `shared`: modelos/DTOs y enums compartidos entre backend y app.
- `server`: API REST Ktor + MySQL (Exposed) + lógica de negocio.
- `composeApp`: app Kotlin Multiplatform + Compose Multiplatform.
- `androidApp`: aplicación Android que consume `composeApp`.

## Estructura (por carpeta)
- `shared/src/commonMain/kotlin/comedorapp/shared/`
  - `Enums.kt`: `Rol`, `EstadoPedido`, `ReputacionEstado`.
  - `Dtos.kt`: contratos de request/response usados por la API y la app.
- `server/src/main/kotlin/comedorapp/server/`
  - `Application.kt`: punto de entrada, configuración Ktor (JSON, CORS, logs, status pages, rutas).
  - `db/DatabaseFactory.kt`: configuración HikariCP/MySQL desde variables de entorno, creación de esquema.
  - `db/tables/Tables.kt`: definición Exposed de todas las tablas del modelo.
  - `db/Seed.kt`: datos de ejemplo (idempotente).
  - `routes/`, `services/`, `auth/`, `push/`, `ai/`: reservados para fases siguientes.
- `composeApp/src/commonMain/kotlin/comedorapp/`
  - `App.kt` + `ui/`: UI Compose y estado de la app (Fase 3).
  - `data/remote`, `data/repository`: cliente Ktor y repositorio (Fase 3).
  - `platform/`: contratos `expect` de token y HTTP; en Fase 6 se suman cámara/QR, GPS y push.
- `androidApp/`: app Android (launcher). Contiene `AndroidManifest.xml`, recursos, `BuildConfig` y el `Application`.
- `docs/`: documentación técnica, API, despliegue y guion de demo.

## Flujo de un pedido (extremo a extremo, objetivo)
1. Estudiante inicia sesión (JWT) y consulta menú (`GET /productos`).
2. Crea pedido (`POST /pedidos`) -> estado `PENDIENTE_CONFIRMACION`.
3. Backend envía push "¿Vas por él?" (FCM). El estudiante confirma (`POST /pedidos/{id}/confirmar`).
4. Empleado ve pedido y avanza estados: `EN_PREPARACION` -> `LISTO`.
5. Al estar `LISTO` se define `limite_recogida`; backend notifica y programa expiración.
6. Estudiante llega y muestra QR / pulsa "Ya llegué" (GPS). Empleado escanea QR y marca `ENTREGADO`.
7. Si no se recoge a tiempo, job marca `NO_RECOGIDO` y registra incumplimiento (afecta reputación).

## Decisiones técnicas (Fase 1)
- **MySQL + Exposed + HikariCP**: cumple stack requerido y permite migrar fácil a Railway.
- **Esquema por código (`SchemaUtils.create`)**: simple para examen; en producción se recomendaría migraciones.
- **Seed idempotente**: facilita pruebas locales repetibles.
- **H2 en tests**: valida esquema/seed sin depender de MySQL instalado.
- **`shared` como KMP**: expone `<target>` Android y JVM; los DTOs los consumen servidor y app.
- **`composeApp` con targets Android + Desktop**: la misma UI/lógica corre en ambos; `androidApp` es el launcher Android delgado para evitar mezclar el plugin de aplicación con KMP en un solo módulo.

## Nota de entorno (Fase 0, Android Studio Panda 4)
- Versiones actuales en el repo (`gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.13.2`, Gradle `8.14.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Room `2.7.1`, KSP `2.1.10-1.0.31`, Navigation Compose (JetBrains) `2.8.0-alpha10`, etc. Estas fueron elegidas como base del proyecto existente; **debes verificar compatibilidad con Android Studio Panda 4** al abrir el proyecto (Sync). Si Panda 4 exige otra combinación, actualizar aquí y en `libs.versions.toml` en la fase correspondiente, registrando el motivo.
- **Decisión API 37:** se compila contra API 36.1 y se ejecuta en emulador API 37. Apuntar `targetSdk = 37` requeriría AGP 9.5 + Gradle 9.6 + Kotlin 2.2+, un salto demasiado grande para esta fase; se documenta y se mantiene AGP 8.13.2.
- Requisito manual Firebase: colocar `composeApp/google-services.json` (no versionado). Backend usa FCM HTTP v1 con credencial desde `FCM_SERVICE_ACCOUNT_JSON` (variable de entorno), proyecto `cafeteriautp-64e96`.

## Pendientes próximos
- Fase 4: persistencia local (Room + DataStore cifrado), QR real, historial offline-first.
- Fase 5: push FCM y confirmación "Voy por él".
- Fase 6: sensores (cámara QR, GPS "Ya llegué") y modo empleado.
- Fase 7: chat, reseñas y asistente IA.
