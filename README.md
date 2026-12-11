# ComedorApp

Aplicación móvil multiplataforma para pedidos anticipados en la cafetería de la **Universidad Politécnica de Tulancingo (UPT)**.

## Problema
Filas largas, menú desconocido y pago en efectivo generan incertidumbre. Sin pago anticipado hay pedidos no recogidos y desperdicio.

## Solución
- El estudiante consulta menú y precios, hace su pedido, elige hora de recogida y recibe un QR.
- **Pago en efectivo al recoger** (no hay pasarela de pago).
- El empleado valida el QR y entrega el pedido.
- Notificaciones push, validación por GPS ("Ya llegué") y asistente de IA.

## Stack
- **Frontend móvil:** Kotlin Multiplatform + Compose Multiplatform (Material 3). Prioridad Android.
- **Backend:** Ktor Server (Kotlin) + Exposed + HikariCP + MySQL.
- **BD:** MySQL 8 (Railway / local).
- **Shared:** DTOs y enums comunes (Kotlin Multiplatform).
- **Persistencia local:** Room KMP + DataStore (fase 4).

## Estructura del monorepo
```
comedorapp/
├── shared/       # DTOs y enums comunes
├── server/       # Ktor API + DB + panel web
├── composeApp/   # App KMP (Android/iOS)
├── docs/         # Arquitectura, API, despliegue, demo
├── gradle/       # Version catalog y wrapper
└── README.md
```

## Requisitos (desarrollo)
- JDK 21+
- Android Studio (para compilar la app Android) / Android SDK
- MySQL 8 (local con Laragon o remoto en Railway)

## Variables de entorno
Copia `.env.example` a `.env` y ajusta los valores. **Nunca subas `.env` al repo.**

Variables principales:
- `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`
- `PORT` (puerto del servidor, Railway lo inyecta)
- `DB_RESET` (solo desarrollo). Si es `true`, borra y recrea todas las tablas en cada arranque y ejecuta seed. **Debe ser `false` o no definirse en producción/Railway.**
- `JWT_SECRET` (secreto largo y aleatorio)
- `FCM_SERVICE_ACCOUNT_JSON` (ruta/contenido JSON de cuenta de servicio Firebase)
- `LLM_API_KEY` (API key del proveedor LLM)

Ver `.env.example` para la lista completa.

## Cómo correr el backend (local)
1. Crea la base de datos MySQL:
   ```sql
   CREATE DATABASE comedorapp CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
2. Configura las variables de entorno (o exporta en la terminal).
3. Ejecuta:
   ```bash
   ./gradlew :server:run
   ```
   En Windows PowerShell:
   ```powershell
   $env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21..."; .\gradlew.bat :server:run
   ```
4. El servidor crea el esquema y carga datos semilla automáticamente si la BD está vacía.

## Pruebas básicas
```bash
./gradlew :server:test :shared:jvmTest
```
Las pruebas de esquema usan H2 en memoria (no requieren MySQL).

## Usuarios de prueba (seed)
| Rol | Correo | Contraseña |
|---|---|---|
| Empleado | empleado@upt.edu.mx | Empleado123! |
| Empleado | admin@upt.edu.mx | Empleado123! |
| Estudiante | alumno1@upt.edu.mx | Alumno123! |
| Estudiante | alumno2@upt.edu.mx | Alumno123! |
| Estudiante | alumno3@upt.edu.mx | Alumno123! |
| Estudiante | alumno4@upt.edu.mx | Alumno123! |
| Estudiante | alumno5@upt.edu.mx | Alumno123! |

## Fase 0 — Checklist manual (Android Studio Panda 4 / entorno)

Antes de avanzar fases, completa estos pasos manuales (no se commitean secretos):

1. **Android Studio Panda 4 (recomendado)**: abre el proyecto desde la raíz (`comedorapp`). Sincroniza Gradle. Verifica que el JDK usado sea compatible (el wrapper/AS suelen manejarlo). Si el target Android aún no está habilitado en `composeApp`, primero confirma que `:shared` y `:server` compilan; la app Android se habilitará en fases siguientes según el plan del proyecto.
2. **Firebase (proyecto existente `cafeteriautp`, id `cafeteriautp-64e96`) — `google-services.json`**:
   - Consola Firebase → Proyecto `cafeteriautp-64e96` → Configuración del proyecto → Tus apps → agrega/usa app Android (paquete que se definirá al habilitar Android en `composeApp`, ej. `comedorapp` o el que definas) → descarga `google-services.json`.
   - Colócalo en `composeApp/google-services.json` (ruta esperada por el plugin de Google Services cuando se habilite). **No lo subas al repo** (ya está en `.gitignore`).
3. **Firebase Cloud Messaging — cuenta de servicio (backend)**:
   - Consola Firebase → Configuración del proyecto → Cuentas de servicio → “Generar nueva clave privada” (JSON).
   - En Railway (servicio backend) define la variable de entorno `FCM_SERVICE_ACCOUNT_JSON` con el **contenido JSON completo** (o la estrategia que documentes en despliegue). También configura `FCM_PROJECT_ID=cafeteriautp-64e96` si se usa en el código.
   - En local, **no** subas el archivo; puedes apuntar por variable a un archivo fuera del repo solo para pruebas manuales si lo implementas así, pero lo recomendado es la variable de entorno.
4. **GitHub + Railway**:
   - Crea el repositorio en GitHub y sube el código (sin `.env`, sin `google-services.json`, sin claves).
   - En Railway: crea proyecto, agrega servicio **MySQL** (anota variables `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`) y un servicio para el backend (Ktor). Configura variables: `PORT` (lo inyecta Railway), las de MySQL, `JWT_SECRET`, `JWT_ISSUER`, `JWT_AUDIENCE`, `JWT_REALM`, `FCM_SERVICE_ACCOUNT_JSON`, `FCM_PROJECT_ID=cafeteriautp-64e96`, y opcionales de IA según `docs/DESPLIEGUE.md`.

### Versiones (referencia actual del repo)
El repo usa (ver `gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.7.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Room `2.7.1`, KSP `2.1.10-1.0.31`, etc. **Debes verificar compatibilidad** con Android Studio Panda 4 en tu máquina (File → Sync Project). Si Panda 4 requiere ajustes de AGP/Kotlin, anótalos en `docs/ARQUITECTURA.md` y actualiza el version catalog en la fase correspondiente.

## Estado por fases
- [x] Fase 0: Checklist de entorno y documentación de pasos manuales (este apartado)
- [x] Fase 1: Estructura monorepo, Gradle, shared, server base, esquema + seed
- [ ] Fase 2: Auth JWT, menú, pedidos, máquina de estados, reputación, jobs
- [ ] Fase 3: App móvil base (tema, navegación, login, menú, carrito)
- [ ] Fase 4: Persistencia local (Room + DataStore), QR, historial
- [ ] Fase 5: Push FCM, confirmación "Voy por él", límite de recogida
- [ ] Fase 6: Sensores (cámara QR, GPS "Ya llegué"), modo empleado
- [ ] Fase 7: Chat, reseñas, asistente IA
- [ ] Fase 8: Panel web empleado
- [ ] Fase 9: Despliegue Railway, APK, documentación final
