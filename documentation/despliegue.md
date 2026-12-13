# Despliegue - ComedorApp (Railway)

El backend se despliega desde la **raíz del monorepo** con el `Dockerfile` incluido.
El servicio necesita `:shared` además de `:server`, por eso el contexto de build es
la raíz del repositorio y no la carpeta `server/`.

## 1. MySQL en Railway
1. Crear un proyecto en Railway.
2. Agregar el servicio **MySQL**.
3. Railway genera las variables `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`,
   `MYSQLUSER` y `MYSQLPASSWORD`; el servicio backend las reutiliza.
4. No escribir credenciales en el código ni en el repositorio.

## 2. Backend (Ktor) en Railway
1. Conectar el repositorio de GitHub al proyecto.
2. Crear un servicio a partir del repo. Railway detecta el `Dockerfile` de la raíz.
3. Configurar el **root directory** del servicio como la raíz del repositorio
   (déjalo vacío / `/`), no como `server/`.
4. Definir las variables de entorno del servicio (ver sección 3).
5. Healthcheck sugerido: `GET /health` (responde `200` sin autenticación).
6. Primer despliegue: el servidor crea el esquema y carga el seed si la BD está vacía.

### Build y arranque dentro del Dockerfile
- **Build:** `./gradlew :server:buildFatJar -PserverOnly=true --no-daemon --console=plain`
- **Artefacto:** `server/build/libs/server-all.jar`
- **Inicio:** `java -jar /app/server.jar`

`-PserverOnly=true` hace que Gradle no configure ni incluya `composeApp`/`androidApp`,
por lo que el build no requiere Android SDK. El build normal de Android Studio
(Propiedades por defecto) no cambia.

El puerto lo define Railway con la variable `PORT`; el código escucha en
`0.0.0.0:$PORT` (por defecto `8080` si la variable no existe).

### Panel web (`/panel`)
- El panel se sirve desde el **mismo servicio** en `https://<servicio>.up.railway.app/panel` (sin servicio ni build adicionales).
- Los archivos están en `server/src/main/resources/static/panel/` y se empaquetan en `server-all.jar`; `-PserverOnly=true` los incluye automáticamente.
- La raíz `/` sigue respondiendo el JSON de la API; no cambies el healthcheck (`/health`).
- Solo entra personal con rol `EMPLEADO`. Un estudiante ve "Esta área es solo para el personal de la cafetería" y el servidor igual devuelve `403` en `/empleado/*`.
- El panel aplica CSP y cabeceras de seguridad (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`). Si en el futuro se sirve detrás de un CDN/proxy, conserva esas cabeceras.
- La sesión usa `sessionStorage` (se pierde al cerrar la pestaña) y el JWT se envía en `Authorization`; no requiere variables nuevas.

## 3. Variables de entorno (solo nombres y para qué sirven)

| Variable | Para qué sirve |
|---|---|
| `MYSQLHOST` | Host del servicio MySQL. |
| `MYSQLPORT` | Puerto del servicio MySQL. |
| `MYSQLDATABASE` | Nombre de la base de datos. |
| `MYSQLUSER` | Usuario de MySQL. |
| `MYSQLPASSWORD` | Contraseña de MySQL. |
| `APP_ENV` | `development` o `production`. En producción se bloquea `DB_RESET` y se avisa si faltan contraseñas demo. |
| `EMPLEADO_PASSWORD` | Contraseña de las cuentas demo de empleado; actualiza el hash al arrancar (sin `DB_RESET`). |
| `ESTUDIANTE_PASSWORD` | Contraseña de las cuentas demo de estudiante; actualiza el hash al arrancar (sin `DB_RESET`). |
| `CORS_ALLOWED_ORIGINS` | Orígenes extra permitidos por CORS (coma). Vacío = solo mismo origen (app/panel). |
| `JWT_SECRET` | Secreto usado para firmar y validar los JWT. |
| `JWT_ISSUER` | Emisor esperado en los JWT. |
| `JWT_AUDIENCE` | Audiencia esperada en los JWT. |
| `JWT_REALM` | Realm mostrado en el reto de autenticación. |
| `CAFETERIA_LAT` | Latitud de la cafetería para la validación GPS. |
| `CAFETERIA_LNG` | Longitud de la cafetería para la validación GPS. |
| `CAFETERIA_RADIUS_METERS` | Radio permitido (metros) para marcar "Ya llegué". |
| `CONFIRMACION_MINUTOS` | Minutos que el estudiante tiene para confirmar un pedido. |
| `LIMITE_RECOGIDA_MINUTOS` | Minutos desde `LISTO` antes de marcar `NO_RECOGIDO`. |
| `LLM_PROVIDER` | Proveedor del asistente de IA (por ejemplo Gemini o compatible). |
| `LLM_API_KEY` | Credencial del proveedor LLM. |
| `LLM_MODEL` | Modelo del proveedor LLM. |
| `FCM_SERVICE_ACCOUNT_JSON` | Contenido o ruta del JSON de cuenta de servicio de Firebase para push. |

Notas:
- **`PORT` la define Railway.** No la fijes manualmente salvo que quieras forzar un
  valor local; el servidor la lee del entorno.
- **`DB_RESET` NUNCA debe estar activo en producción.** Si vale `true` (o equivalente),
  el servidor borra y recrea todas las tablas al arrancar. En Railway debe omitirse o
  quedar en `false`. Además, el servidor **se niega a arrancar** si `DB_RESET=true` y
  detecta `APP_ENV=production` o `RAILWAY_ENVIRONMENT`, para evitar borrar la base desplegada.
- **Contraseñas demo:** define `EMPLEADO_PASSWORD` y `ESTUDIANTE_PASSWORD` en el servicio.
  Al arrancar, el servidor actualiza los hashes de las cuentas del seed de forma
  idempotente y sin `DB_RESET`; nunca imprime las contraseñas. Si `APP_ENV=production`
  y faltan ambas, el log muestra una advertencia clara.
- **CORS:** por defecto no se permite ningún origen cruzado (la app móvil y el panel son
  del mismo origen). Solo define `CORS_ALLOWED_ORIGINS` si agregas un dominio externo.
- **`FCM_SERVICE_ACCOUNT_JSON`** acepta dos formatos:
  - **Railway/producción:** el **contenido JSON completo** de la cuenta de servicio
    (una sola línea o con saltos de línea; se pega como valor de la variable).
  - **Local:** la **ruta absoluta** al archivo JSON de la cuenta de servicio (guárdalo
    fuera del control de versiones).
  - Si falta o es inválido, el servidor arranca y atiende pedidos normalmente: solo
    registra un aviso y omite los envíos push. No es un requisito para el backend.
  - No se necesita `FCM_PROJECT_ID`: el `project_id` se lee del propio JSON.

### Asistente de IA (`LLM_*`)
- **`LLM_API_KEY`**: obligatoria para habilitar `POST /asistente/chat`. Se envía siempre
  en el encabezado `x-goog-api-key` (nunca en la URL ni en los logs). Si falta o está
  vacía, el servidor arranca normal y solo ese endpoint responde `503 LLM_NOT_CONFIGURED`.
- **`LLM_MODEL`**: modelo de Gemini (por defecto `gemini-3.8-flash`). Si el proveedor
  responde `404`, el log pide revisar esta variable; usa el nombre exacto que acepte la API.
- **`LLM_PROVIDER`**: proveedor del asistente; hoy `GEMINI`. Se deja como variable de
  configuración para futuros proveedores.
- Timeout del cliente: 20 s. Los errores del proveedor se traducen a mensajes claros
  (`LLM_AUTH`, `LLM_MODEL`, `LLM_RATE_LIMIT`, `LLM_NETWORK`) sin exponer la llave.
- La llave es un secreto del servicio: no se escribe en el repositorio, ni en
  `local.properties`, ni en capturas/documentación.

### FCM: proyecto y archivos por entorno
- Proyecto Firebase del equipo (el `project_id` se lee del JSON).
- **Backend:** cuenta de servicio en una carpeta local ignorada por git y variable
  `FCM_SERVICE_ACCOUNT_JSON`.
- **Android:** descargar `google-services.json` del proyecto Firebase y colocarlo en
  `androidApp/google-services.json` (ignorado por git, nunca se commitea).
- El plugin `com.google.gms.google-services` se aplica **solo si** existe
  `androidApp/google-services.json`. Sin ese archivo el build de Android sigue
  funcionando (sin push), y el build del backend con `-PserverOnly=true` no se ve
  afectado porque no incluye `androidApp`.
- Para probar: inicia sesión en la app, abre **Cuenta → Notificaciones → Enviar
  notificación de prueba**. Si responde `503`, la credencial FCM no está configurada en
  el servidor. El emulador debe ser una imagen **con Google Play** (no `google_apis`)
  para que FCM funcione.

## 4. Zonas horarias
El backend trabaja siempre en **UTC**, independientemente de la zona del servidor:

- Los campos `creadoEn`, `confirmadoEn`, `limiteRecogida`, `entregadoEn`,
  `confirmacionExpiraEn`, `horaRecogida`, `restringidoHasta` y `vigenteHasta` se
  serializan como ISO-8601 con sufijo `Z` (por ejemplo `2026-05-13T14:30:00Z`).
- `confirmacionExpiraEn` y `limiteRecogida` los calcula el servidor con
  `CONFIRMACION_MINUTOS` y `LIMITE_RECOGIDA_MINUTOS`.
- La app interpreta esos instantes como UTC y los muestra en la zona horaria del
  dispositivo (`America/Mexico_City` en el celular).
- MySQL se conecta con `serverTimezone=UTC`; no se usan horas locales del servidor.

## 5. App móvil: URL del backend
- **Release y demo:** por defecto `https://cafeteria-upt-production.up.railway.app`
  (propiedades `baseUrlRelease` y `baseUrlDemo`). Para apuntar a otro servidor:
  `-PbaseUrlDemo=https://tu-servicio.up.railway.app` o en `local.properties`.
- **Demo (APK instalable):** `.\gradlew.bat :androidApp:assembleDemo`. Salida:
  `androidApp/build/outputs/apk/demo/androidApp-demo.apk`. Versión `1.0.0-demo`, firmada
  con la llave de depuración; apunta por HTTPS a Railway.
- **Debug:** por defecto `http://10.0.2.2:8080` (localhost del PC desde el emulador).
  Para apuntar a un servidor remoto sin tocar código, define `baseUrlDebug` en
  `local.properties` o como propiedad Gradle:
  ```properties
  baseUrlDebug=https://tu-servicio.up.railway.app
  ```
  ```
  ./gradlew :androidApp:assembleDebug -PbaseUrlDebug=https://tu-servicio.up.railway.app
  ```
- El tráfico HTTP sin cifrar solo se permite en debug para `10.0.2.2`, `localhost` y
  `127.0.0.1`. Para un servidor remoto usa **HTTPS** (release y debug remoto).

## 6. Notas de producción
- Restringir CORS cuando el dominio final esté definido.
- Rotar `JWT_SECRET` antes de publicar.
- Hacer respaldos de MySQL y no ejecutar `DB_RESET` en producción.
- Mantener `FCM_SERVICE_ACCOUNT_JSON` como secreto del servicio; nunca subir la cuenta
  de servicio ni `google-services.json` al repositorio.
- Verificar `GET /health` después de cada despliegue.
