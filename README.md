# ComedorApp

Aplicación multiplataforma para pedidos anticipados en la cafetería de la
**Universidad Politécnica de Tulancingo (UPT)**. El estudiante pide desde el celular y
paga **en efectivo al recoger**; la cafetería administra los pedidos desde una app de
empleado y un panel web servido por el mismo backend.

- Servidor (producción): <https://cafeteria-upt-production.up.railway.app>
- Panel web: <https://cafeteria-upt-production.up.railway.app/panel>
- API JSON: `/`, documentación en [`docs/API.md`](docs/API.md)

## Funcionalidad

El catálogo semilla incluye **10 categorías y 69 productos reales** de la cafetería
(con precios, tiempo de preparación, stock y productos empaquetados).

- **Estudiante:** menú con categorías, precios, disponibilidad y tiempo de preparación;
  carrito; pedido con hora de recogida; QR; confirmación “Voy por él”; historial;
  reseñas de productos; chat con la cafetería; asistente de IA.
- **Cafetería:** app de empleado (pedidos, escáner QR, cuenta) y **panel web** con
  tablero en tiempo real, validación de QR, chat, administración de menú y promociones,
  y resumen del día.
- **Push:** FCM HTTP v1 para pedido creado, confirmado, listo, recordatorio, no recogido,
  cancelado y mensajes de chat.
- **Sensores:** GPS puntual con validación Haversine en el servidor (“Ya llegué”) y
  cámara con ML Kit para leer el QR del pedido.
- **Offline-first:** menú, historial y datos del usuario se leen desde Room; las
  escrituras requieren conexión y muestran mensajes claros.
- **Asistente:** Gemini con prompt armado en el servidor, menú real y validación de
  productos sugeridos.

## Arquitectura (resumen)

```
App Android estudiante ─┐
App Android empleado ───┼── HTTPS/JWT ──> Ktor (Railway) ──> MySQL
Panel web /panel ───────┘                    │
                                             ├─> Firebase Cloud Messaging (push)
                                             └─> Gemini API (asistente)
```

Monorepo Gradle:

```
shared/       DTOs y enums comunes (KMP)
server/       Ktor + Exposed + MySQL + panel web estático
composeApp/   UI/lógica KMP con Compose Multiplatform + Room
androidApp/   Launcher Android (builds debug, demo y release)
docs/         API, arquitectura, despliegue, demo, presentación y preguntas
documentation/ Copia sincronizada para GitBook
```

Detalle completo en [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md).

## Requisitos

- JDK 21+
- Android Studio / Android SDK (para la app)
- MySQL 8 (local o Railway)

## Variables de entorno (solo nombres)

Copia `.env.example` y ajusta los valores. **Nunca subas `.env` ni credenciales al repo.**

- Base de datos: `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`
- Servidor: `PORT`, `APP_ENV`, `JWT_SECRET`, `JWT_ISSUER`, `JWT_AUDIENCE`, `JWT_REALM`
- Reglas de negocio: `CONFIRMACION_MINUTOS`, `LIMITE_RECOGIDA_MINUTOS`,
  `CAFETERIA_LAT`, `CAFETERIA_LNG`, `CAFETERIA_RADIUS_METERS`
- Cuentas demo: `EMPLEADO_PASSWORD`, `ESTUDIANTE_PASSWORD` (si se definen, el servidor
  actualiza sus hashes al arrancar, sin `DB_RESET` y de forma idempotente)
- Push: `FCM_SERVICE_ACCOUNT_JSON` (contenido JSON en Railway o ruta local)
- Asistente: `LLM_PROVIDER`, `LLM_API_KEY`, `LLM_MODEL`
- CORS: `CORS_ALLOWED_ORIGINS` (vacío = solo mismo origen)
- `DB_RESET`: solo desarrollo. En producción/Railway el servidor **rechaza** arrancar con
  `DB_RESET=true`.

## Correr el backend

1. Crea la base de datos:
   ```sql
   CREATE DATABASE comedorapp CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
2. Exporta las variables de entorno (o usa `.env` con tu cargador preferido).
3. Ejecuta:
   ```bash
   ./gradlew :server:run
   ```
   En Windows: `.\gradlew.bat :server:run`.

El servidor crea el esquema y carga el seed si la base está vacía. La API queda en
`http://localhost:8080` y el panel en `http://localhost:8080/panel`.

## Correr la app Android

1. Inicia el backend en el puerto `8080`.
2. Abre el proyecto en Android Studio, sincroniza Gradle y ejecuta el módulo
   `androidApp` en un emulador.
3. **Debug** apunta a `http://10.0.2.2:8080` (localhost del PC desde el emulador); en
   release y demo se usa HTTPS.
4. APK de desarrollo:
   ```powershell
   .\gradlew.bat :androidApp:assembleDebug
   ```
   Salida: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

> El emulador debe ser una imagen **con Google Play** para push y FusedLocation. Sin
> `androidApp/google-services.json` la app compila pero no recibe push.

## Generar el APK de demo (examen)

```powershell
.\gradlew.bat :androidApp:assembleDemo
```

- Salida: `androidApp/build/outputs/apk/demo/androidApp-demo.apk`
- Versión `1.0.0-demo`, API `https://cafeteria-upt-production.up.railway.app`
- Firmado con la llave de depuración: **no requiere ni sube ningún keystore**.
- Instalación: `adb install -r androidApp\build\outputs\apk\demo\androidApp-demo.apk`

## Pruebas

```bash
./gradlew :server:test              # H2 en memoria, sin MySQL
./gradlew :composeApp:desktopTest   # Room/DAOs en JVM
./gradlew :androidApp:assembleDebug
./gradlew :server:buildFatJar -PserverOnly=true   # jar para Docker/Railway
```

Las pruebas del servidor cubren auth, pedidos, reputación, llegada GPS, push (FCM
simulado), chat, reseñas, asistente (LLM simulado), panel, seguridad y límites de login.

## Cuentas demo (seed)

| Rol | Correo | Contraseña |
|---|---|---|
| Empleado | `empleado@upt.edu.mx`, `admin@upt.edu.mx` | según `EMPLEADO_PASSWORD` |
| Estudiante | `alumno1@upt.edu.mx` … `alumno5@upt.edu.mx` | según `ESTUDIANTE_PASSWORD` |

En desarrollo local, si no defines esas variables, el seed usa contraseñas de ejemplo
solo para pruebas. En producción define ambas variables.

## Documentación

- [`docs/API.md`](docs/API.md): endpoints, reglas y errores.
- [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md): arquitectura, navegación móvil/web y seguridad.
- [`docs/DESPLIEGUE.md`](docs/DESPLIEGUE.md): Railway, Docker, variables y `/panel`.
- [`docs/DEMO.md`](docs/DEMO.md): guion de 8–10 minutos, checklist y plan B.
- [`docs/PRESENTACION.md`](docs/PRESENTACION.md): diapositivas y diagramas Mermaid.
- [`docs/PREGUNTAS_CODIGO.md`](docs/PREGUNTAS_CODIGO.md): preguntas de defensa con archivos.
- [`documentation/`](documentation/): copia para GitBook.

## Estado por fases

- [x] Fase 0: entorno y documentación inicial
- [x] Fase 1: monorepo, Gradle, shared, servidor base, esquema y seed
- [x] Fase 2: auth JWT, menú, pedidos, estados, reputación y jobs
- [x] Fase 3: app móvil base (tema, navegación, login, menú, carrito)
- [x] Fase 4: persistencia local (Room + DataStore), QR e historial
- [x] Fase 5: push FCM, confirmación “Voy por él” y límite de recogida
- [x] Fase 6: sensores (cámara QR, GPS “Ya llegué”) y modo empleado
- [x] Fase 7: chat, reseñas y asistente de IA
- [x] Fase 8: panel web de la cafetería
- [x] Fase 9: seguridad, APK demo, documentación y presentación
