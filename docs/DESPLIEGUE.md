# Despliegue - ComedorApp (Railway)

## 1. MySQL en Railway
1. Crear proyecto en Railway.
2. Agregar servicio **MySQL**.
3. Railway provee variables: `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`.
4. No hardcodear credenciales en el código.

## 2. Backend (Ktor) en Railway
1. Conectar el repo de GitHub al proyecto Railway.
2. Configurar variables de entorno del servicio backend:
   - `PORT` (Railway lo inyecta)
   - `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`
   - `JWT_SECRET` (secreto largo aleatorio)
   - `FCM_SERVICE_ACCOUNT_JSON` (opcional en dev)
   - `LLM_API_KEY` (opcional en dev)
3. Build/Start (ejemplo con Gradle):
   - Build: `./gradlew :server:installDist`
   - Start: `./server/build/install/server/bin/server`
4. Verificar `GET /health`.

## 3. App móvil
- Configurar `BASE_URL` por build variant:
  - debug: `http://10.0.2.2:8080` (emulador Android) o IP local
  - release: URL pública de Railway (`https://...`)

## Notas
- El esquema y seed se crean al iniciar el servidor si la BD está vacía.
- Para producción, restringir CORS y rotar `JWT_SECRET`.
- El detalle paso a paso con capturas/comandos se completa en Fase 9.
