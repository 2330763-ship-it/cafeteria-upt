# DESPLIEGUE

El backend se despliega desde la **raíz del monorepo** con el `Dockerfile` incluido. El servicio necesita `:shared` además de `:server`, por lo que el contexto de build es la raíz del repositorio y no la carpeta `server/`.

## 1. MySQL en Railway

{% stepper %}
{% step %}
### Crear un proyecto en Railway

Crear un proyecto en Railway.
{% endstep %}

{% step %}
### Agregar MySQL

Agregar el servicio **MySQL**.
{% endstep %}

{% step %}
### Usar las variables generadas por Railway

Railway genera las variables `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER` y `MYSQLPASSWORD`; el servicio backend las reutiliza.
{% endstep %}

{% step %}
### No incluir credenciales en el repositorio

No escribir credenciales en el código ni en el repositorio.
{% endstep %}
{% endstepper %}

## 2. Backend (Ktor) en Railway

{% stepper %}
{% step %}
### Conectar el repositorio

Conectar el repositorio de GitHub al proyecto.
{% endstep %}

{% step %}
### Crear el servicio

Crear un servicio a partir del repo. Railway detecta el `Dockerfile` de la raíz.
{% endstep %}

{% step %}
### Configurar el directorio raíz

Configurar el **root directory** del servicio como la raíz del repositorio (déjalo vacío / `/`), no como `server/`.
{% endstep %}

{% step %}
### Definir las variables de entorno

Definir las variables de entorno del servicio. Consulta la sección [Variables de entorno](despliegue.md#3-variables-de-entorno-solo-nombres-y-para-qué-sirven).
{% endstep %}

{% step %}
### Configurar el healthcheck

Healthcheck sugerido: `GET /health` (responde `200` sin autenticación).
{% endstep %}

{% step %}
### Realizar el primer despliegue

El servidor crea el esquema y carga el seed si la BD está vacía.
{% endstep %}
{% endstepper %}

### Build y arranque dentro del Dockerfile

* **Build:** `./gradlew :server:buildFatJar -PserverOnly=true --no-daemon --console=plain`
* **Artefacto:** `server/build/libs/server-all.jar`
* **Inicio:** `java -jar /app/server.jar`

`-PserverOnly=true` hace que Gradle no configure ni incluya `composeApp`/`androidApp`, por lo que el build no requiere Android SDK. El build normal de Android Studio (Propiedades por defecto) no cambia.

El puerto lo define Railway con la variable `PORT`; el código escucha en `0.0.0.0:$PORT` (por defecto `8080` si la variable no existe).

## 3. Variables de entorno (solo nombres y para qué sirven)

| Variable                   | Para qué sirve                                                         |
| -------------------------- | ---------------------------------------------------------------------- |
| `MYSQLHOST`                | Host del servicio MySQL.                                               |
| `MYSQLPORT`                | Puerto del servicio MySQL.                                             |
| `MYSQLDATABASE`            | Nombre de la base de datos.                                            |
| `MYSQLUSER`                | Usuario de MySQL.                                                      |
| `MYSQLPASSWORD`            | Contraseña de MySQL.                                                   |
| `JWT_SECRET`               | Secreto usado para firmar y validar los JWT.                           |
| `JWT_ISSUER`               | Emisor esperado en los JWT.                                            |
| `JWT_AUDIENCE`             | Audiencia esperada en los JWT.                                         |
| `JWT_REALM`                | Realm mostrado en el reto de autenticación.                            |
| `CAFETERIA_LAT`            | Latitud de la cafetería para la validación GPS.                        |
| `CAFETERIA_LNG`            | Longitud de la cafetería para la validación GPS.                       |
| `CAFETERIA_RADIUS_METERS`  | Radio permitido (metros) para marcar "Ya llegué".                      |
| `CONFIRMACION_MINUTOS`     | Minutos que el estudiante tiene para confirmar un pedido.              |
| `LIMITE_RECOGIDA_MINUTOS`  | Minutos desde `LISTO` antes de marcar `NO_RECOGIDO`.                   |
| `LLM_PROVIDER`             | Proveedor del asistente de IA (por ejemplo Gemini o compatible).       |
| `LLM_API_KEY`              | Credencial del proveedor LLM.                                          |
| `LLM_MODEL`                | Modelo del proveedor LLM.                                              |
| `FCM_SERVICE_ACCOUNT_JSON` | Contenido o ruta del JSON de cuenta de servicio de Firebase para push. |

{% hint style="info" %}
**`PORT` la define Railway.** No la fijes manualmente salvo que quieras forzar un valor local; el servidor la lee del entorno.
{% endhint %}

{% hint style="danger" %}
**`DB_RESET` NUNCA debe estar activo en producción.** Si vale `true` (o equivalente), el servidor borra y recrea todas las tablas al arrancar. En Railway debe omitirse o quedar en `false`.
{% endhint %}

### `FCM_SERVICE_ACCOUNT_JSON`

`FCM_SERVICE_ACCOUNT_JSON` acepta dos formatos:

* **Railway/producción:** el **contenido JSON completo** de la cuenta de servicio (una sola línea o con saltos de línea; se pega como valor de la variable).
* **Local:** la **ruta absoluta** al archivo JSON, por ejemplo `C:\laragon\www\cafeteriaupt\server\secrets\test-1d821707-firebase-adminsdk-fbsvc-9774411239.json`.
* Si falta o es inválido, el servidor arranca y atiende pedidos normalmente: solo registra un aviso y omite los envíos push. No es un requisito para el backend.
* No se necesita `FCM_PROJECT_ID`: el `project_id` se lee del propio JSON.

### FCM: proyecto y archivos por entorno

* Proyecto Firebase: `test-1d821707`.
* **Backend:** cuenta de servicio en `server/secrets/` (ignorada por git) y variable `FCM_SERVICE_ACCOUNT_JSON`.
* **Android:** descargar `google-services.json` del proyecto Firebase y colocarlo en `androidApp/google-services.json` (ignorado por git, nunca se commitea).
* El plugin `com.google.gms.google-services` se aplica **solo si** existe `androidApp/google-services.json`. Sin ese archivo el build de Android sigue funcionando (sin push), y el build del backend con `-PserverOnly=true` no se ve afectado porque no incluye `androidApp`.
* Para probar: inicia sesión en la app, abre **Cuenta → Notificaciones → Enviar notificación de prueba**. Si responde `503`, la credencial FCM no está configurada en el servidor. El emulador debe ser una imagen **con Google Play** (no `google_apis`) para que FCM funcione.

## 4. Zonas horarias

El backend trabaja siempre en **UTC**, independientemente de la zona del servidor:

* Los campos `creadoEn`, `confirmadoEn`, `limiteRecogida`, `entregadoEn`, `confirmacionExpiraEn`, `horaRecogida`, `restringidoHasta` y `vigenteHasta` se serializan como ISO-8601 con sufijo `Z` (por ejemplo `2026-05-13T14:30:00Z`).
* `confirmacionExpiraEn` y `limiteRecogida` los calcula el servidor con `CONFIRMACION_MINUTOS` y `LIMITE_RECOGIDA_MINUTOS`.
* La app interpreta esos instantes como UTC y los muestra en la zona horaria del dispositivo (`America/Mexico_City` en el celular).
* MySQL se conecta con `serverTimezone=UTC`; no se usan horas locales del servidor.

## 5. App móvil: URL del backend

### Release

Se lee la propiedad Gradle `baseUrlRelease`. Se puede pasar con `-PbaseUrlRelease=https://tu-servicio.up.railway.app` o definirla en `local.properties` (no versionado). Si no se define, se usa la URL de respaldo del proyecto.

### Debug

Por defecto: `http://10.0.2.2:8080` (localhost del PC desde el emulador).

Para apuntar a un servidor remoto sin tocar código, define `baseUrlDebug` en `local.properties` o como propiedad Gradle:

```properties
baseUrlDebug=https://tu-servicio.up.railway.app
```

```bash
./gradlew :androidApp:assembleDebug -PbaseUrlDebug=https://tu-servicio.up.railway.app
```

El tráfico HTTP sin cifrar solo se permite en debug para `10.0.2.2`, `localhost` y `127.0.0.1`. Para un servidor remoto usa **HTTPS** (release y debug remoto).

## 6. Notas de producción

* Restringir CORS cuando el dominio final esté definido.
* Rotar `JWT_SECRET` antes de publicar.
* Hacer respaldos de MySQL y no ejecutar `DB_RESET` en producción.
* Mantener `FCM_SERVICE_ACCOUNT_JSON` como secreto del servicio; nunca subir la cuenta de servicio ni `google-services.json` al repositorio.
* Verificar `GET /health` después de cada despliegue.
