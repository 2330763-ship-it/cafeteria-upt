# Arquitectura - ComedorApp (Fase 1)

## Visión general
Monorepo con 3 módulos Gradle:
- `shared`: modelos/DTOs y enums compartidos entre backend y app.
- `server`: API REST Ktor + MySQL (Exposed) + lógica de negocio.
- `composeApp`: app Kotlin Multiplatform + Compose Multiplatform.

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
  - `data/local/database|dao`, `data/preferences`, `data/remote`: capas de datos (fase 3-4).
  - `models/`, `repository/`: dominio y repositorio offline-first (fase 4).
  - `ui/navigation|screens|components|theme`: UI Compose.
  - `platform/`: contratos `expect` para cámara/QR, GPS y push.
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
- **`shared` como KMP JVM (fase 1)**: compila en este entorno sin Android SDK; en Fase 3 se agregarán targets Android/iOS.
- **composeApp con target desktop temporal**: permite validar estructura Compose común en Windows sin SDK Android; el target Android se agrega en Fase 3.

## Nota de entorno (Fase 0, Android Studio Panda 4)
- Versiones actuales en el repo (`gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.7.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Room `2.7.1`, KSP `2.1.10-1.0.31`, Navigation Compose (JetBrains) `2.8.0-alpha10`, etc. Estas fueron elegidas como base del proyecto existente; **debes verificar compatibilidad con Android Studio Panda 4** al abrir el proyecto (Sync). Si Panda 4 exige otra combinación, actualizar aquí y en `libs.versions.toml` en la fase correspondiente, registrando el motivo.
- Requisito manual Firebase: colocar `composeApp/google-services.json` (no versionado). Backend usa FCM HTTP v1 con credencial desde `FCM_SERVICE_ACCOUNT_JSON` (variable de entorno), proyecto `cafeteriautp-64e96`.

## Pendientes próximos
- Fase 2: JWT, rutas reales, máquina de estados, reputación y jobs de expiración.
- Fase 3: navegación, pantallas, Koin, ApiService real.
