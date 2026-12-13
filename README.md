# ComedorApp

Aplicación móvil multiplataforma para pedidos anticipados en la cafetería de la **Universidad Politécnica de Tulancingo (UPT)**.

## Problema
Filas largas, menú desconocido y pago en efectivo generan incertidumbre. Sin pago anticipado hay pedidos no recogidos y desperdicio.

## Solución
- El estudiante consulta menú y precios, hace su pedido, elige hora de recogida y recibe un QR.
- **Pago en efectivo al recoger** (no hay pasarela de pago).
- El empleado valida el QR y entrega el pedido.
- Notificaciones push (implementadas), validación por GPS ("Ya llegué") y asistente de IA (fases posteriores).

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
├── composeApp/   # App KMP + Compose Multiplatform (UI y lógica comunes)
├── androidApp/   # Launcher Android (depende de composeApp)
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
- `FCM_SERVICE_ACCOUNT_JSON` (ruta local o contenido JSON de cuenta de servicio Firebase; proyecto `test-1d821707`)
- `CAFETERIA_LAT`, `CAFETERIA_LNG`, `CAFETERIA_RADIUS_METERS` (ubicación y radio permitido para validar "Ya llegué"; por defecto `20.0833`, `-98.3667`, `150`)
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

## Cómo correr la app Android junto al backend (local)
1. Inicia MySQL y el backend en el puerto `8080`:
   ```powershell
   .\gradlew.bat :server:run
   ```
2. Abre el proyecto desde la raíz en **Android Studio** y sincroniza Gradle (File → Sync Project with Gradle Files).
3. En el selector de configuración elige el módulo **androidApp** y el emulador **Pixel_10_Pro** (API 37), luego **Run**.
   - El módulo ejecutable es `androidApp`; reutiliza toda la UI y lógica de `composeApp`.
   - **Debug** apunta a `http://10.0.2.2:8080` (desde el emulador, `10.0.2.2` es la `localhost` de tu PC).
   - **Release** apunta a `https://comedorapp.up.railway.app` y solo permite HTTPS.
4. Compila el APK de debug desde terminal:
   ```powershell
   .\gradlew.bat :androidApp:assembleDebug
   ```
   APK resultante: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.
5. Instálalo manualmente en un emulador encendido:
   ```powershell
   adb install -r androidApp\build\outputs\apk\debug\androidApp-debug.apk
   adb shell am start -n mx.edu.upt.comedorapp/.MainActivity
   ```
6. Inicia sesión con un usuario de prueba (ver tabla de seed). Ej.: `alumno1@upt.edu.mx` (contraseña según `ESTUDIANTE_PASSWORD`).
7. Para probar push: en **Cuenta → Notificaciones** deja el interruptor activo, acepta el permiso de Android 13+ y pulsa **Enviar notificación de prueba**. El emulador debe ser una imagen **con Google Play** (no `google_apis`). Requiere `google-services.json` en `androidApp/` y `FCM_SERVICE_ACCOUNT_JSON` configurado en el backend.

Notas:
- El tráfico HTTP en claro solo se permite en **debug** (`androidApp/src/debug/res/xml/network_security_config.xml`); **release** exige HTTPS.
- El token JWT se guarda en DataStore, cifrado en Android con Keystore (`TokenCipher`); en Desktop queda sin cifrado de hardware (entorno de pruebas).
- Si usas un dispositivo físico en lugar del emulador, cambia la `API_BASE_URL` de debug por la IP de tu PC en la red local.
- El plugin de Google Services se aplica solo si existe `androidApp/google-services.json`; sin ese archivo la app compila pero no recibe push.

## Probar los sensores en el emulador (Fase 6)

Necesitas un emulador **con Google Play** (para FusedLocation) o al menos una imagen `google_apis` con servicios de Google actualizados. La cámara del emulador se puede simular sin cámara física.

### Ubicación (estudiante → "Ya llegué")
1. Inicia el backend con `CAFETERIA_LAT`/`CAFETERIA_LNG` apuntando a la cafetería (por defecto `20.0833`, `-98.3667`). Para la prueba puedes usar esas mismas coordenadas.
2. En el emulador abre **Extended Controls → Location**. Escribe la latitud/longitud de la cafetería y pulsa **Set Location** para simular que estás dentro del radio.
3. En la app inicia sesión como estudiante (`alumno1@upt.edu.mx`, contraseña según `ESTUDIANTE_PASSWORD`), confirma un pedido y espera a que un empleado lo pase a `EN_PREPARACION` o `LISTO`.
4. Pulsa **Ya llegué**. Acepta el permiso de ubicación (Android lo pide solo en ese momento).
   - Dentro del radio: verás "Llegada registrada" y el empleado recibirá el push `ESTUDIANTE_LLEGO`.
   - Fuera del radio: cambia la ubicación simulada a un punto lejano y repite; la app mostrará `422` con la distancia aproximada y el radio permitido.
5. Para probar permiso denegado: en **Ajustes → Apps → ComedorApp → Permisos → Ubicación** elige "No permitir"; la app ofrecerá abrir los ajustes. También prueba con la ubicación del sistema desactivada.

### Cámara / QR (empleado)
1. Inicia sesión como empleado (`empleado@upt.edu.mx`, contraseña según `EMPLEADO_PASSWORD`). La app abre el modo empleado con pestañas **Pedidos**, **Escáner QR** y **Cuenta**.
2. Genera un pedido de estudiante y pásalo a `EN_PREPARACION` o `LISTO`; el QR aparece en la pantalla del estudiante.
3. Para la cámara del emulador abre **Extended Controls → Camera**:
   - **Webcam:** usa la cámara de tu PC y muestra el QR en la pantalla del monitor.
   - **Virtual scene:** elige un entorno y coloca una imagen del QR en la escena (o usa una segunda ventana con el QR).
   - Alternativa sin cámara: usa **Código manual** en la app y escribe el `PED-…` que aparece bajo el QR del estudiante.
4. Escanea o ingresa el código. Resultados esperados: entregado, "ya fue entregado", "no se encontró" o "estado inválido". El permiso de cámara se explica y, si se bloquea, la app ofrece abrir los ajustes; al salir de la pestaña la cámara se libera.

## Pruebas b?sicas
```bash
./gradlew :server:test :shared:jvmTest
```
Las pruebas de esquema/seed del servidor usan H2 en memoria (no requieren MySQL). Incluyen `NotificacionServiceTest` (eventos, deduplicación, token inválido y servidor sin credenciales) con un `FcmClient` simulado, `GeoTest` (distancias Haversine conocidas) y `LlegadaIntegrationTest` (llegada dentro/fuera del radio, estados inválidos, usuario ajeno).

Pruebas de persistencia local (Room KMP, DAOs/mapeo) en JVM desktop:
```bash
./gradlew :composeApp:desktopTest
```

Compilaci?n Android (debug):
```bash
./gradlew :androidApp:assembleDebug
```

## Probar el panel web de la cafetería (Fase 8)
1. Arranca el backend (`./gradlew :server:run` o el fat jar) y abre `http://localhost:8080/panel`.
2. Inicia sesión con un empleado del seed (`empleado@upt.edu.mx`, contraseña según `EMPLEADO_PASSWORD`). Si pruebas con un estudiante, debe mostrarse "Esta área es solo para el personal de la cafetería" y no entrar.
3. **Pedidos:** crea un pedido desde la app móvil. Debe aparecer en *Pendiente de confirmar* en ≤5 s (polling). Confírmalo desde la app y usa **Marcar listo** en el panel; verifica la cuenta regresiva de recogida, la marca "Ya llegó" y las acciones válidas.
4. **QR:** al estar *Listo*, pega el código `PED-…` que muestra la app del estudiante en **Validar código QR** y comprueba el mensaje de entregado. Repite con el mismo código: debe indicar que ya fue entregado. Si el navegador soporta `BarcodeDetector`, prueba **Cámara**.
5. **Chat:** abre 💬 en una tarjeta, envía un mensaje y verifica que llega a la app del estudiante; responde desde la app y comprueba el polling cada 4 s y la insignia de no leídos. En un pedido entregado el chat queda de solo lectura.
6. **Menú:** busca un producto, cambia su disponibilidad y edita precio/stock con los campos rápidos. Abre **Editar** o **+ Nuevo producto**, valida los campos y guarda. Prueba "Menú del día": cambia la descripción de la torta/burrito del día y verifícala en la app móvil. Intenta borrar un producto con pedidos: el panel no lo permite y explica que se desactive.
7. **Promociones:** crea una promoción con vigencia y precio, edítala, desactívala/actívala y bórrala. Comprueba que la app móvil refleja los cambios.
8. **Resumen:** revisa las tarjetas (efectivo entregado, entregados, no recogidos, promedio confirmación→entrega) y el gráfico de barras; usa **Actualizar** tras entregar otro pedido.
9. Recarga la página, cambia entre tema claro/oscuro y prueba en una ventana angosta (tablet/celular). Navega solo con teclado (Tab/Enter/Esc) y verifica que el foco del teclado se mantenga tras el refresco automático.

## Usuarios de prueba (seed)
| Rol | Correo | Contraseña |
|---|---|---|
| Empleado | empleado@upt.edu.mx | ver `EMPLEADO_PASSWORD` |
| Empleado | admin@upt.edu.mx | ver `EMPLEADO_PASSWORD` |
| Estudiante | alumno1@upt.edu.mx | ver `ESTUDIANTE_PASSWORD` |
| Estudiante | alumno2@upt.edu.mx | ver `ESTUDIANTE_PASSWORD` |
| Estudiante | alumno3@upt.edu.mx | ver `ESTUDIANTE_PASSWORD` |
| Estudiante | alumno4@upt.edu.mx | ver `ESTUDIANTE_PASSWORD` |
| Estudiante | alumno5@upt.edu.mx | ver `ESTUDIANTE_PASSWORD` |

> En desarrollo local, si no defines esas variables, el seed usa contraseñas de
> ejemplo solo para pruebas. En producción (`APP_ENV=production` o Railway) define
> `EMPLEADO_PASSWORD` y `ESTUDIANTE_PASSWORD`: el servidor actualiza los hashes al
> arrancar, sin `DB_RESET` y de forma idempotente.

## Fase 0 — Checklist manual (Android Studio Panda 4 / entorno)

Antes de avanzar fases, completa estos pasos manuales (no se commitean secretos):

1. **Android Studio Panda 4 (recomendado)**: abre el proyecto desde la raíz (`comedorapp`). Sincroniza Gradle. Verifica que el JDK usado sea compatible (el wrapper/AS suelen manejarlo). Si el target Android aún no está habilitado en `composeApp`, primero confirma que `:shared` y `:server` compilan; la app Android se habilitará en fases siguientes según el plan del proyecto.
2. **Firebase (proyecto `test-1d821707`) — `google-services.json`**:
   - Consola Firebase → Proyecto `test-1d821707` → Configuración del proyecto → Tus apps → app Android con paquete `mx.edu.upt.comedorapp` → descarga `google-services.json`.
   - Colócalo en `androidApp/google-services.json`. **No lo subas al repo** (ya está en `.gitignore`). El plugin se aplica solo si el archivo existe.
3. **Firebase Cloud Messaging — cuenta de servicio (backend)**:
   - Consola Firebase → Configuración del proyecto → Cuentas de servicio → “Generar nueva clave privada” (JSON).
   - En local usa la **ruta** al JSON en `FCM_SERVICE_ACCOUNT_JSON` (puedes guardarlo en `server/secrets/`, ignorado por git). En Railway pega el **contenido JSON completo**.
   - No se necesita `FCM_PROJECT_ID`: el backend lee `project_id` del JSON. Si la credencial falta o es inválida, el servidor sigue funcionando sin push.
   - Nunca subas el JSON de la cuenta de servicio ni `google-services.json` al repositorio.
4. **GitHub + Railway**:
   - Crea el repositorio en GitHub y sube el código (sin `.env`, sin `google-services.json`, sin claves).
   - En Railway: crea proyecto, agrega servicio **MySQL** (anota variables `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`) y un servicio para el backend (Ktor). Configura variables: `PORT` (lo inyecta Railway), las de MySQL, `JWT_SECRET`, `JWT_ISSUER`, `JWT_AUDIENCE`, `JWT_REALM`, `FCM_SERVICE_ACCOUNT_JSON` (contenido JSON), y opcionales de IA según `docs/DESPLIEGUE.md`.

### Versiones (referencia actual del repo)
El repo usa (ver `gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.13.2`, Gradle `8.14.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Koin `4.0.2`, Room `2.7.1`, KSP `2.1.10-1.0.31`, Firebase BoM `35.2.0`, Google Services `4.6.0`, etc. **Debes verificar compatibilidad** con Android Studio Panda 4 en tu máquina (File → Sync Project). Si Panda 4 requiere ajustes de AGP/Kotlin, anótalos en `docs/ARQUITECTURA.md` y actualiza el version catalog en la fase correspondiente.

## Estado por fases
- [x] Fase 0: Checklist de entorno y documentación de pasos manuales (este apartado)
- [x] Fase 1: Estructura monorepo, Gradle, shared, server base, esquema + seed
- [x] Fase 2: Auth JWT, menú, pedidos, máquina de estados, reputación, jobs
- [x] Fase 3: App móvil base (tema, navegación, login, menú, carrito)
- [x] Fase 4: Persistencia local (Room + DataStore), QR, historial
- [x] Fase 5: Push FCM, confirmación "Voy por él", límite de recogida
- [x] Fase 6: Sensores (cámara QR, GPS "Ya llegué"), modo empleado
- [x] Fase 7: Chat, reseñas, asistente IA
- [x] Fase 8: Panel web empleado (pedidos, QR, chat, menú, promociones, resumen)
- [ ] Fase 9: Despliegue Railway, APK, documentación final
