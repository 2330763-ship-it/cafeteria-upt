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

## Estado por fases
- [x] Fase 1: Estructura monorepo, Gradle, shared, server base, esquema + seed
- [ ] Fase 2: Auth JWT, menú, pedidos, máquina de estados, reputación, jobs
- [ ] Fase 3: App móvil base (tema, navegación, login, menú, carrito)
- [ ] Fase 4: Persistencia local (Room + DataStore), QR, historial
- [ ] Fase 5: Push FCM, confirmación "Voy por él", límite de recogida
- [ ] Fase 6: Sensores (cámara QR, GPS "Ya llegué"), modo empleado
- [ ] Fase 7: Chat, reseñas, asistente IA
- [ ] Fase 8: Panel web empleado
- [ ] Fase 9: Despliegue Railway, APK, documentación final
