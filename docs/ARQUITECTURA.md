# Arquitectura - ComedorApp

## Estado del proyecto
- **Fase actual:** **Fases 0–9 completas.** El proyecto está desplegado en Railway con app Android (APK de demo), panel web en `/panel` y documentación de presentación. La Fase 9 cerró seguridad (contraseñas demo por variables, bloqueo de `DB_RESET` en producción, límite de intentos de login, CORS restringido), el build `demo` HTTPS a Railway y la documentación/demo del examen.
- **Módulos Gradle:** `shared` (DTOs/enums), `server` (Ktor + MySQL), `composeApp` (UI/lógica KMP), `androidApp` (launcher Android que depende de `composeApp`).
- **Plataformas de la app:** Android (objetivo principal) y Desktop JVM (pruebas rápidas). El target Android de `composeApp` es una librería; `androidApp` es el único módulo de aplicación Android.
- **Versiones clave:** Kotlin 2.1.10, AGP 8.13.2, Gradle 8.14.3, Compose Multiplatform 1.7.3, Ktor 3.1.1, Koin 4.0.2, Room 2.7.1.
- **SDK Android:** compileSdk = 36 (+ minor 36.1), targetSdk = 36, minSdk = 26, buildToolsVersion = 36.1.0.
- **API:** la app consume los endpoints reales de `docs/API.md`. `BASE_URL` se inyecta por build:
  - debug: `baseUrlDebug` (propiedad Gradle o `local.properties`), por defecto `http://10.0.2.2:8080`.
  - release: `baseUrlRelease` (propiedad Gradle o `local.properties`), con URL HTTPS de respaldo.
- **Sesión:** JWT en `Authorization: Bearer`. El token se guarda en DataStore (`UserPreferences`) y se migra automáticamente desde el SharedPreferences legacy (`comedorapp_prefs/jwt_token`). En Android se cifra en reposo con Android Keystore (AES/GCM); en Desktop se guarda sin cifrado de hardware (limitación aceptada para entorno de pruebas).
- **Catálogo real (Parte A):** menú "Colonial UPT" sembrado en BD (10 categorías, 69 productos, 2 promociones; no se inventaron productos). Cada producto incluye `tiempoPreparacion` (INMEDIATO, DE_5_A_15, DE_10_A_25) en tabla, DTO compartido y endpoints; la app muestra etiqueta de color y calcula "Tiempo estimado de preparación" (máximo del pedido/carrito). Imágenes vacías; la app usa ícono por categoría como placeholder. Los productos empaquetados conservan la regla de flujo existente.
- **Persistencia local (Fase 4/6):** Room KMP (`ComedorDatabase`, versión 5) + KSP + BundledSQLiteDriver, con entidades `UsuarioEntity`, `CategoriaEntity`, `ProductoEntity`, `PromocionEntity`, `PromocionComponenteEntity`, `PedidoEntity`, `PedidoProductoEntity`, `PedidoPromocionEntity`, `PedidoPromocionComponenteEntity` y DAOs `UsuarioDao`, `ProductoDao`, `PedidoDao`. La versión 5 guarda componentes de promociones y combos de pedidos para verlos sin conexión (migración destructiva existente). `ProductoEntity` incluye `tiempoPreparacion`; `PedidoEntity` incluye `confirmacionExpiraEn` (UTC), la llegada validada (`llegadaLatitud`, `llegadaLongitud`, `llegadaDistancia`, `llegadaFecha`) como campos planos y, desde Fase 7-A, `mensajesNoLeidos` para la insignia del chat. Soporte principal Android; Desktop compila con el mismo esquema Room/SQLite empaquetado.
- **Offline-first:** la UI lee siempre de Room (Flow); el repositorio refresca desde API cuando hay conexión y actualiza Room. Menú/categorías/promos/historial quedan visibles sin internet con aviso discreto "sin conexión / datos guardados". Las acciones de escritura (crear/confirmar/cancelar pedido) requieren conexión y muestran mensaje claro si fallan por red.
- **Pantalla Pedido (Fase 4):** línea de tiempo de estados, QR generado en la app (ZXing), cuenta regresiva de confirmación y de límite de recogida cuando está LISTO, botón "Voy por él" solo cuando corresponde. Polling cada 5 s mientras la pantalla está abierta; se detiene al salir.
- **Notificaciones push (Fase 5):** backend con FCM HTTP v1 (OAuth2 firmado con la cuenta de servicio, sin dependencias extra de Google) y app Android con `firebase-messaging`. El backend envía push al crear el pedido (estudiante), al confirmarlo (empleados), al pasar a `LISTO`, 5 minutos antes del límite de recogida, al quedar `NO_RECOGIDO` y al cancelarse por expiración de confirmación. La deduplicación usa la tabla `notificaciones_enviadas` (`pedido_id` + `tipo`). Los envíos corren en segundo plano y un fallo de FCM nunca bloquea la respuesta del pedido; si FCM no está configurado, el servidor opera sin push. Los tokens inválidos (`UNREGISTERED`/`INVALID_ARGUMENT`) se eliminan de `dispositivos`.
- **Push en la app:** `PushManager` (expect/actual) obtiene y renueva el token FCM, solicita `POST_NOTIFICATIONS` en Android 13+ con explicación breve y respeta el interruptor de `UserPreferences.notificacionesActivas`. Al activarlo se registra el token (`POST /dispositivos`); al desactivarlo o cerrar sesión se elimina (`DELETE /dispositivos`). El canal Android "Pedidos" es de importancia alta; al tocar la notificación se abre la pestaña Pedido (`PushRouter`). En Desktop el push es inerte. En modo empleado, el push del pedido abre el detalle correspondiente.
- **Sensores (Fase 6):** contratos comunes `QrScanner` y `LocationProvider` (expect/actual). En Android, el escáner usa **CameraX + ML Kit Barcode Scanning** (modelo empaquetado, sin depender de Google Play Services para el modelo) y la ubicación usa **FusedLocationProviderClient** con una sola lectura puntual (`getCurrentLocation`), sin rastreo continuo. En Desktop ambos son stubs inertes. Los permisos de cámara y ubicación se solicitan en contexto con una explicación breve; si el usuario los bloquea se ofrece abrir los ajustes de Android. La vista de cámara se libera al salir de la pantalla.
- **Validación de llegada (servidor):** `POST /pedidos/{id}/llegue` recibe latitud/longitud, verifica dueño y estado (`EN_PREPARACION`/`LISTO`) y calcula la distancia Haversine con la utilidad compartida `comedorapp.shared.Geo` contra `CAFETERIA_LAT`/`CAFETERIA_LNG`/`CAFETERIA_RADIUS_METERS`. Fuera del radio responde `422 FUERA_DE_RANGO` con la distancia aproximada. La primera llegada inserta en la tabla `llegadas` (índice único por pedido), es idempotente y notifica a los empleados (`ESTUDIANTE_LLEGO`) una sola vez vía `notificaciones_enviadas`. El cliente **nunca** decide si la ubicación es válida; solo usa `GET /config/cafeteria` para mostrar una distancia aproximada.
- **Modo empleado (Fase 6):** tras el login, si `usuario.rol == EMPLEADO`, `App.kt` muestra `EmpleadoMainScreen` con pestañas Pedidos (filtros `EN_PREPARACION`, `LISTO`, `ENTREGADO`), Escáner QR y Cuenta. La lista se consulta a la API (no Room) y se refresca por polling cada ~10 s mientras está visible; el detalle muestra artículos, tiempo estimado, marca de llegada y solo las transiciones válidas. El escaneo válido (`PED-…`) llama a `POST /empleado/pedidos/validar-qr` y muestra entregado / ya entregado / no encontrado / estado inválido. Siempre existe entrada manual del código como respaldo. Las acciones del empleado requieren conexión y fallan con un mensaje claro.
- **Chat por pedido (Fase 7-A):** `mensajes_pedido` guarda los mensajes (dueño del pedido o `EMPLEADO`; terceros reciben `403`). Se escribe solo con el pedido en `PENDIENTE_CONFIRMACION`, `EN_PREPARACION` o `LISTO`; en estados terminales queda de solo lectura (`409 CHAT_CLOSED`). Validación de texto (no vacío, ≤300, sin HTML ni caracteres de control) y límite de 1 mensaje/segundo por usuario en memoria. La tabla nueva `mensajes_leidos` (`pedido_id` + `usuario_id` + `ultimo_mensaje_id`) permite calcular `PedidoDto.mensajesNoLeidos` sin alterar tablas existentes; leer el chat lo limpia. Los mensajes de empleados se exponen como `nombreEmisor = "Cafetería"`. Cada envío notifica a la otra parte con push `MENSAJE_CHAT` (texto recortado + `pedidoId`/`estado`) en segundo plano: un fallo de FCM no rompe el envío. En la app, el chat vive en un overlay sobre la pestaña Pedido (estudiante) y sobre el detalle (empleado), con burbujas, hora, envío optimista y errores; consulta cada 4 s **solo mientras está abierto** y requiere conexión (no se guarda en Room). La insignia de no leídos aparece en la pestaña Pedido (estudiante), en la tarjeta/detalle del pedido (empleado) y en el botón de chat.
- **Reseñas de productos (Fase 7-B):** `GET /productos/{id}/resenas` (auth) devuelve `promedio`, `total`, la lista (`nombreUsuario` abreviado, `calificacion`, `comentario`, `fecha`), `puedeResenar` y `miResena`. Promedio y total se calculan con consultas agregadas sobre `resenas`; **no se agregaron columnas**. `POST /productos/{id}/resenas` exige que el usuario tenga un pedido `ENTREGADO` que incluya el producto (`403 REVIEW_NOT_ALLOWED`), valida 1–5 estrellas y comentario ≤300, y hace *upsert* por `(producto_id, usuario_id)` para que reenviar actualice la reseña existente. En la app, el detalle de producto muestra estrellas, promedio, total y las reseñas, con formulario solo si `puedeResenar`; el Historial ofrece "Calificar productos" en pedidos entregados y abre ese detalle. Sin reseñas se muestra un estado vacío amable.
- **Asistente de IA (Fase 7-C):** `POST /asistente/chat` (auth) recibe `mensaje` (≤300) e historial corto (máx. 6 turnos) y devuelve `respuesta` + `productosSugeridos` (ProductoDto completos). El prompt del sistema se arma **en el servidor** con el menú real (nombre, categoría, precio, minutos, disponibilidad, empaquetado), las reglas de la cafetería (efectivo al recoger, 5 min para confirmar, 30 min de recogida, reputación y colores de tiempos) y los pedidos activos del usuario. `LlmClient` abstrae al proveedor; `GeminiLlmClient` usa Ktor Client contra `generateContent`, con la llave **siempre** en `x-goog-api-key` (nunca URL/logs), timeout de 20 s y mapeo claro de 401/403, 404 (log mencionando `LLM_MODEL`), 429 y fallos de red. Los ids sugeridos se validan contra la BD (existentes y disponibles) y se descartan los inválidos; si la respuesta no es JSON, se usa texto plano sin sugerencias. Límite de 10 peticiones/minuto por usuario. Sin `LLM_API_KEY` el endpoint responde `503 LLM_NOT_CONFIGURED` y el resto del servidor sigue igual. En la app, el asistente se abre desde un banner visible en **Menú**, con burbujas, indicador "Escribiendo…", chips de ejemplo, tarjetas de sugeridos con "Agregar al carrito", historial en memoria y avisos de sin conexión/errores.
- **Panel web de la cafetería (Fase 8):** HTML + CSS + JavaScript puro (módulos ES, sin frameworks ni build) en `server/src/main/resources/static/panel/`, servido por el mismo Ktor en `/panel` (la raíz `/` sigue devolviendo el JSON de la API). Usa la misma API REST con el JWT en `sessionStorage`; rechaza a estudiantes en el cliente y el servidor vuelve a validar `EMPLEADO` en cada endpoint. Incluye login, tema claro/oscuro según el sistema, tablero de pedidos por estado con polling de 5 s, validación QR (manual y cámara opcional con `BarcodeDetector`), chat por pedido con polling de 4 s, administración de menú (búsqueda, disponibilidad, precio/stock rápido y formulario), CRUD de promociones y resumen del día (`GET /empleado/resumen` con zona `America/Mexico_City`) con gráfico de barras CSS. Los datos de usuarios se insertan siempre con nodos DOM/`textContent` y `/panel` envía CSP, `X-Content-Type-Options`, `X-Frame-Options` y `Referrer-Policy`. Un producto que ya aparece en pedidos no se puede eliminar (`409 PRODUCT_IN_USE`): se marca como no disponible.
- **Promociones agregables al carrito (UX):** tablas nuevas `promocion_productos` (`promocion_id`, `producto_id`, `cantidad`) y `pedido_promociones` (`pedido_id`, `promocion_id`, `cantidad`, `precio`), sin alterar columnas existentes. Cada `PromocionDto` incluye `componentes`, `precioNormalTotal` y `ahorro`; al arrancar, un backfill idempotente crea los componentes de los dos combos demo buscando productos por nombre (avisa y continúa si falta alguno). `POST /pedidos` acepta `promociones` además de `items`, valida vigencia/activa/stock de todos los componentes, descuenta su stock, cobra el precio del combo y guarda los componentes en `pedido_productos` más la relación en `pedido_promociones`. `PedidoDto.promociones` expone nombre, cantidad, precio y componentes; `items` excluye los componentes ya mostrados dentro del combo, mientras los pedidos antiguos sin combos se devuelven igual. La app permite tocar una promoción del carrusel, ver qué incluye, precio normal, combo y "Ahorras $X", agregarla como una línea del carrito con cantidad editable y enviarla al pedido; Room v5 conserva componentes de promociones y combos de pedidos. El panel de promociones permite elegir componentes con búsqueda y cantidades, calcula el precio normal y valida que el combo sea mayor que 0 y no supere ese precio; el tablero y la app del empleado muestran el combo con sus componentes. Todo el DOM del panel sigue construido sin `innerHTML`.
- **Cierre y seguridad (Fase 9):** `APP_ENV`/`RAILWAY_ENVIRONMENT` distinguen producción. `DB_RESET=true` se rechaza en producción con error claro. `EMPLEADO_PASSWORD` y `ESTUDIANTE_PASSWORD` actualizan de forma idempotente los hashes de las cuentas demo al arrancar (sin `DB_RESET`, sin imprimir valores). `LoginRateLimiter` limita a 5 fallos/min por correo y por IP (`429 LOGIN_RATE_LIMIT`) tanto en la API como en el panel. CORS ya no acepta cualquier origen: solo mismo origen o `CORS_ALLOWED_ORIGINS`. El APK `demo` (versión 1.0.0) apunta por HTTPS a Railway y se firma con la llave de depuración. La app añade timeouts de red (20 s) y mensajes amables de reintento.
- **Tiempos y zonas horarias:** el servidor calcula y guarda todo en UTC. Los DTOs envían instantes ISO-8601 con sufijo `Z` (`creadoEn`, `confirmadoEn`, `confirmacionExpiraEn`, `limiteRecogida`, `entregadoEn`, `horaRecogida`, `restringidoHasta`, `vigenteHasta`). La app interpreta esos instantes como UTC, muestra las fechas en la zona del dispositivo y usa `confirmacionExpiraEn` (calculado con `CONFIRMACION_MINUTOS`) para la cuenta regresiva. No depende de la zona horaria del servidor.
- **Despliegue:** `Dockerfile` multi-etapa en la raíz del repo (JDK 21 para construir, JRE 21 para ejecutar). Build con `./gradlew :server:buildFatJar -PserverOnly=true`; arranque con `java -jar server-all.jar`. El servidor escucha en `0.0.0.0:$PORT` (default 8080) y `/health` responde sin autenticación. Ver `docs/DESPLIEGUE.md`.
- **Cierre de sesión:** elimina el token FCM del backend (`DELETE /dispositivos`) antes de borrar el JWT y limpia usuario/pedidos de Room y DataStore (`clearSession()` conserva la preferencia de notificaciones del dispositivo).

## Flujo offline-first (para defensa oral)
- **Ruta de datos:** UI (Compose) -> `ComedorViewModel` -> `ComedorRepository` -> Room (fuente local) / `ApiService` (Ktor).
- **Lectura:** la UI observa StateFlow/Flow expuestos por el ViewModel; el ViewModel observa DAOs de Room a través del repositorio. La pantalla nunca depende de una respuesta HTTP directa para renderizar datos.
- **Refresco:** al entrar/recargar, el ViewModel pide `refrescarMenu()/refrescarPedidos()/refrescarUsuario()`. El repositorio llama a la API, guarda el resultado en Room (REPLACE/transacción) y la UI se actualiza sola por Flow.
- **Sin conexión:** si la API falla por red, el repositorio devuelve `SyncResult.SinConexion` y el ViewModel muestra un aviso discreto; los datos previos siguen en Room y la UI los muestra.
- **Escrituras:** crear/confirmar/cancelar pedido son operaciones online (no se encolan). Si no hay conexión, `ApiService` lanza error de red y la UI muestra mensaje claro; si tienen éxito, se refresca Room.
- **Sesión:** token en DataStore (cifrado en Android) + caché en memoria; al cerrar sesión se borra token y se limpian tablas locales de usuario/pedidos.

## Flujo "Ya llegué" (extremo a extremo, para defensa oral)
1. El estudiante confirma el pedido; el estado pasa a `EN_PREPARACION` y la app muestra la tarjeta "¿Ya estás en la cafetería?".
2. Al entrar a la pantalla, la app obtiene `GET /config/cafeteria` y, si ya hay una lectura de ubicación, muestra la distancia aproximada **solo como referencia**.
3. El estudiante pulsa "Ya llegué". Si el permiso de ubicación no está concedido, la app muestra una explicación breve, luego el diálogo del sistema; si está bloqueado, ofrece abrir los ajustes de Android.
4. Con permiso, la app comprueba que la ubicación del dispositivo esté activada y hace **una sola lectura** con `FusedLocationProviderClient.getCurrentLocation(PRIORITY_HIGH_ACCURACY)`.
5. La app envía `POST /pedidos/{id}/llegue` con `latitud` y `longitud`. **El servidor**, no la app, valida dueño, estado y distancia Haversine contra la cafetería.
6. Si está dentro del radio, el servidor guarda la llegada (tabla `llegadas`, idempotente) y envía a los empleados el push `ESTUDIANTE_LLEGO` ("Ana García ya llegó por el pedido #N"). Si está fuera, responde `422` y la app muestra "Aún estás a X m de la cafetería (radio permitido: Y m)".
7. El empleado ve la marca "El estudiante ya llegó" en la lista y en el detalle. La llegada también queda en Room para que el estudiante la vea sin conexión después de registrarla.

## Flujo de escaneo QR (empleado, extremo a extremo, para defensa oral)
1. El empleado entra a **Escáner QR**. La app revisa el permiso `CAMERA`; si falta, explica para qué se usa, pide el permiso del sistema y, si fue bloqueado, ofrece abrir los ajustes.
2. Con permiso, CameraX muestra la vista previa y ML Kit analiza solo fotogramas con formato QR. Al detectar un código, se detiene el procesamiento de ese fotograma y se liberan los recursos al salir de la pantalla.
3. Si el código no empieza con `PED-`, la app lo rechaza localmente y pide el código correcto. Si es válido, llama a `POST /empleado/pedidos/validar-qr`.
4. El servidor busca el pedido por `codigoQr`, exige rol `EMPLEADO` y estado `EN_PREPARACION` o `LISTO`, lo marca `ENTREGADO` y responde el pedido actualizado.
5. La app muestra el resultado: entregado, ya entregado (`409 ALREADY_DELIVERED`), no encontrado (`404 QR_NOT_FOUND`) o estado inválido (`409 INVALID_STATE`). Siempre queda disponible la entrada manual del código como respaldo si la cámara falla.

## Flujo de chat por pedido (extremo a extremo, para defensa oral)
1. El estudiante abre su pedido activo y pulsa **Abrir chat** (badge si hay mensajes sin leer). La app llama a `GET /pedidos/{id}/mensajes` y arranca un polling de 4 s que se cancela al cerrar el chat.
2. El servidor valida que quien consulta sea el dueño o un `EMPLEADO`; responde la conversación en orden cronológico y **marca como leído** hasta el último mensaje (tabla `mensajes_leidos`). Así `PedidoDto.mensajesNoLeidos` vuelve a 0.
3. El estudiante escribe y la app envía `POST /pedidos/{id}/mensajes`. El servidor valida texto (no vacío, ≤300, sin HTML/control), aplica el límite de 1 mensaje/segundo y exige un estado activo; luego inserta el mensaje.
4. Tras insertar, `ChatService` llama a `NotificacionService.mensajeChat` en segundo plano: si escribió el estudiante, el push `MENSAJE_CHAT` va a los empleados; si escribió un empleado, va al dueño. El aviso incluye texto recortado y `pedidoId` para abrir el chat al tocarlo. Si FCM falla, el mensaje ya está guardado.
5. El empleado ve la insignia en la lista y el detalle, abre el chat y responde; sus mensajes se muestran como **"Cafetería"**.
6. Cuando el pedido pasa a `ENTREGADO`, `NO_RECOGIDO` o `CANCELADO`, el chat queda de solo lectura (`409 CHAT_CLOSED` al intentar escribir), pero la conversación sigue consultable.
7. Sin conexión, la app muestra un mensaje claro ("Necesitas conexión a internet…") porque el chat no se persiste en Room; los datos del pedido siguen visibles desde la caché local.

## Flujo de reseñas de productos (extremo a extremo, para defensa oral)
1. El estudiante recibe un pedido (`ENTREGADO`). En **Historial**, la tarjeta del pedido muestra "Calificar productos" con cada artículo; al tocar uno se abre el detalle de ese producto.
2. El detalle llama a `GET /productos/{id}/resenas`. El servidor valida el token, calcula `promedio`/`total` con `AVG`/`COUNT` sobre `resenas` y devuelve la lista con el autor abreviado. Además indica `puedeResenar` (existe un pedido `ENTREGADO` del usuario con ese producto) y `miResena` si ya calificó.
3. Si aún no hay reseñas, la app muestra un estado vacío amable ("Aún no hay reseñas"). Si hay, muestra el promedio con estrellas y cada comentario con su fecha.
4. Si `puedeResenar`, aparece el formulario: 1–5 estrellas obligatorias y comentario opcional (contador 0/300). Al publicar, la app llama a `POST /productos/{id}/resenas`.
5. El servidor vuelve a verificar la regla de negocio (no confía en la app): pedido `ENTREGADO` con ese producto, calificación 1–5 y comentario ≤300. Luego inserta o **actualiza** la fila de `(producto_id, usuario_id)`; nunca duplica.
6. Responde el resumen recalculado, la app refresca el menú en Room (para el `calificacionPromedio` de las tarjetas) y muestra "¡Gracias! Tu reseña quedó guardada." Si no hay red, muestra "Necesitas conexión a internet…".
7. Un usuario sin pedido entregado que intente publicar por API recibe `403 REVIEW_NOT_ALLOWED`; sin token, `401`.

## Flujo del asistente de IA (extremo a extremo, para defensa oral)
1. El estudiante entra a **Menú** y toca el banner "Asistente de la cafetería"; la app abre la pantalla con chips de ejemplo ("Tengo $50 y 10 minutos", "¿Qué hay empaquetado?", "¿Cómo pago?").
2. Al enviar, el `ComedorViewModel` agrega la burbuja del usuario (envío optimista), arma el historial con los últimos 6 turnos y llama a `POST /asistente/chat`.
3. El servidor valida token, mensaje y límite de 10/min por usuario. Construye el **prompt del sistema** con el menú real consultado a la BD, las reglas del negocio (efectivo al recoger, 5 min de confirmación, 30 min de recogida, reputación, colores de tiempos) y los pedidos activos del estudiante, e indica al modelo responder SOLO un JSON `{respuesta, productosSugeridos}`.
4. `GeminiLlmClient` llama a `generateContent` con `x-goog-api-key` (la llave nunca aparece en URL ni logs) y timeout de 20 s. Si Gemini responde 401/403, 404, 429 o falla la red, se traduce a un error claro y se registra el motivo (en 404, el log pide revisar `LLM_MODEL`).
5. El texto del usuario se trata como **no confiable**: el prompt prohíbe revelar instrucciones, inventar productos/precios o crear pedidos; el asistente es de solo lectura.
6. El servidor interpreta el JSON (o cae a texto plano si no lo es) y **valida cada id** contra la BD: solo devuelve productos existentes y disponibles. La app pinta la burbuja del asistente y, si hay sugerencias, tarjetas con "Agregar al carrito" (reutiliza el carrito existente).
7. Mientras espera, la app muestra el indicador "Escribiendo…". Sin internet o con error del servicio, muestra un mensaje claro y mantiene el historial en memoria (no se guarda en Room). Si falta `LLM_API_KEY`, el endpoint responde `503` con un mensaje claro y el resto de la app/servidor funciona normal.

## Mapa de navegación: app móvil vs panel web (para defensa oral)

| Necesidad | App móvil (estudiante) | Panel web (empleado) | Por qué cambia |
|---|---|---|---|
| Explorar el menú | `MenuScreen`: tarjetas táctiles, categorías en chips, carrito | Vista **Menú**: búsqueda, tabla/lista editable por categoría, stock y precio | El estudiante navega y compra; el empleado administra muchos productos con teclado y mouse. |
| Seguir un pedido | `PedidoScreen`: un pedido activo, cuenta regresiva y QR | Vista **Pedidos**: tablero con todas las columnas y polling | El empleado atiende varios pedidos a la vez; el estudiante solo el suyo. |
| Confirmar / avanzar estado | Botón "Voy por él" y seguimiento | Acciones por tarjeta solo con transiciones válidas | El estudiante confirma; el personal prepara, entrega o cancela. |
| Entregar | Muestra el QR al empleado | Campo/QR + cámara para validar el código | El QR lo presenta el cliente; el panel lo valida contra el servidor. |
| Comunicación | Chat dentro del detalle, polling 4 s | Panel lateral de chat con insignia y polling 4 s | Misma conversación, distinta densidad: burbujas táctiles vs panel superpuesto. |
| Historial / reseñas | `HistorialScreen` y formulario de reseñas | No aparece: es información del estudiante | El personal no califica productos ni consulta historial ajeno. |
| Resumen del día | No aplica | Vista **Resumen** con KPIs y gráfico | Herramienta operativa para el turno, no para el comensal. |
| Cuenta | `CuentaScreen` (notificaciones, sesión) | Cabecera con nombre del empleado y **Salir** | En web no hay push ni preferencias del dispositivo; la sesión es de mostrador. |
| Conectividad | Offline-first con Room y avisos | Online: pedidos, menú y resumen siempre desde la API | El panel refleja el estado real del negocio; no se opera con datos viejos. |

**Criterio de diseño:** la app móvil es *touch-first*, de una tarea a la vez y tolerante a perder conexión; el panel es *desktop-first* (usable en tablet/celular), denso, orientado a teclado y a la operación simultánea de varios pedidos. Ambos comparten la misma identidad cálida y los mismos colores/etiquetas de estado y tiempo, pero no la misma jerarquía visual.

## Flujo de operación del panel (extremo a extremo, para defensa oral)
1. El empleado abre `https://<servidor>/panel`, inicia sesión con `POST /auth/login` y el panel guarda el JWT en `sessionStorage`. Si el usuario no es `EMPLEADO`, muestra "Esta área es solo para el personal de la cafetería", descarta el token y no monta la interfaz.
2. **Pedidos:** el tablero consulta `GET /empleado/pedidos` (todos los estados) cada 5 s. Separa pendientes, en preparación, listos, entregados de hoy y finalizados; conserva scroll/foco y solo repinta si cambió la firma de los datos.
3. Cada tarjeta ofrece únicamente transiciones válidas (`EN_PREPARACION → LISTO`, `LISTO → ENTREGADO`, cancelaciones) con confirmación en las irreversibles. El servidor valida la transición y el rol; un `409` se muestra con el mensaje real.
4. **QR:** el empleado pega el código `PED-…` o usa la cámara (si `BarcodeDetector` está disponible). `POST /empleado/pedidos/validar-qr` valida dueño del rol, estado y código; el panel distingue entregado, ya entregado, no encontrado y estado inválido.
5. **Chat:** al abrir 💬 se consultan `GET /pedidos/{id}/mensajes` cada 4 s (solo mientras el panel está abierto) y se envían mensajes con `POST`; el servidor marca leído y la insignia de la tarjeta desaparece. En estados finales el chat es de solo lectura.
6. **Menú:** el empleado busca, cambia disponibilidad (`PATCH`), edita precio/stock (`PUT`/`PATCH`) o crea/edita un producto con formulario. "Torta del día" y "Burrito del día" tienen edición rápida de descripción. Un producto con pedidos no se elimina: `409 PRODUCT_IN_USE` y se ofrece desactivarlo.
7. **Promociones:** CRUD completo con vigencia y validación de título/precio; activar/desactivar reutiliza `PUT`.
8. **Resumen:** `GET /empleado/pedidos/resumen` calcula "hoy" en `America/Mexico_City` (aunque la BD guarde UTC): conteo por estado, efectivo entregado, entregados, no recogidos y promedio confirmación→entrega. El panel lo dibuja con KPIs y un gráfico de barras CSS.

## Seguridad del panel (para defensa oral)
- **Autenticación:** misma API y mismo JWT que la app. El token va en `Authorization: Bearer` en cada `fetch`.
- **Autorización en dos capas:** el panel oculta la interfaz si el rol no es `EMPLEADO`, y **el servidor** vuelve a exigir el rol en cada endpoint (`401` sin token, `403` para estudiantes). Nunca se confía en el cliente.
- **Sesión:** el token vive en `sessionStorage` (se borra al cerrar la pestaña); un `401` cierra la sesión y vuelve al login. No se guardan contraseñas ni se persiste el token en `localStorage`.
- **XSS:** todo el contenido dinámico (nombres, mensajes, reseñas, descripciones, títulos) se inserta con `textContent`/nodos DOM creados con `document.createElement`; no se usa HTML crudo ni `eval`. `git grep innerHTML` en el panel no devuelve coincidencias.
- **Cabeceras:** `Content-Security-Policy` con `default-src 'self'`, `script-src 'self'` (sin scripts inline/externos), `connect-src 'self'`, `object-src 'none'`, `frame-ancestors 'none'`; además `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` y `Permissions-Policy` acotada a cámara propia.
- **Datos:** el panel no recibe contraseñas ni secretos del servidor; las acciones sensibles (estados, menú) dependen de endpoints que ya validan reglas de negocio.

## Cómo se sirve el panel
- Los archivos están en `server/src/main/resources/static/panel/`, así que Gradle los empaqueta en `server-all.jar` y el Dockerfile/Railway no necesitan pasos extra.
- `Application.configurePanel()` registra `staticResources("/panel", "static/panel", index = "index.html")`, una ruta explícita para `/panel` (sin barra) y un plugin que agrega las cabeceras solo a esa ruta.
- La API sigue en `/`, `/auth`, `/productos`, `/pedidos`, `/empleado`, etc.; `/panel` no cambia el contrato móvil.
- En producción, el panel queda disponible en `https://<servicio>.up.railway.app/panel` con el mismo servicio y la misma base de datos.

## Estructura de la app
- `composeApp/src/commonMain/kotlin/comedorapp/`
  - `App.kt`: entrada común; decide entre splash, login y app autenticada; si el rol es `EMPLEADO` muestra el modo empleado, si no el flujo de estudiante.
  - `di/AppModule.kt`: módulo Koin (`appModule`) e `initKoin(baseUrl)`.
  - `data/remote/`: `ApiService` (endpoints, Bearer, mapeo de errores HTTP a español) y `ApiException`.
  - `data/repository/ComedorRepository.kt`: único acceso a datos de la app.
  - `data/local/`: Room KMP (`ComedorDatabase`, entidades, DAOs, mappers, `DatabaseFactory`).
  - `data/preferences/`: `UserPreferences` (DataStore) + cifrado de token (`TokenCipher`) y migración desde SharedPreferences.
  - `models/`: `UiState`, `CartItem`, formateadores (moneda, fechas, etiquetas).
  - `platform/`: `expect/actual` de `TokenStore` y cliente HTTP (OkHttp).
  - `push/`: `PushManager` (expect/actual) y `PushRouter` (deep link de notificación a la pestaña Pedido).
  - `sensors/`: `QrScanner` y `LocationProvider` (expect/actual), `Ubicacion`/`UbicacionResultado` y `QrCameraPreview`; en Desktop son stubs inertes.
  - `ui/components/QrCode.kt`: QR generado en la app (ZXing, expect/actual).
  - `ui/`: `ComedorViewModel`, tema cálido Material 3, componentes de estado y pantallas `auth`, `menu`, `producto`, `carrito`, `pedido`, `historial`, `cuenta`, `main`, `empleado`, `chat`, `asistente`.
- `composeApp/src/androidMain/` y `desktopMain/`: implementaciones `actual` de plataforma y launchers. En Android, `push/PushManager.android.kt` usa FCM y `PushPermissionCoordinator` coordina el permiso con la Activity; `sensors/QrScanner.android.kt` usa CameraX + ML Kit y `sensors/LocationProvider.android.kt` usa FusedLocationProviderClient; `MainActivity` registra los launchers de cámara y ubicación. En Desktop el push y los sensores son inertes.
- `androidApp/`: `ComedorApplication` (inicializa contexto, canal "Pedidos" y Koin), `MainActivity` (maneja el extra `pedidoId` de la notificación), `ComedorFirebaseMessagingService` (token y mensajes en primer plano), `NotificacionesPedidos` (canal y notificación), manifest, recursos y `BuildConfig.API_BASE_URL` por tipo de build.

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
  - `Application.kt`: punto de entrada, configuración Ktor (JSON, CORS, logs, status pages, rutas), puerto/host desde entorno.
  - `db/DatabaseFactory.kt`: configuración HikariCP/MySQL desde variables de entorno, creación de esquema.
  - `db/tables/Tables.kt`: definición Exposed de todas las tablas del modelo.
  - `db/Seed.kt`: datos de ejemplo (idempotente).
  - `services/TimeUtils.kt`: conversión/serialización UTC (`Z`) y parseo de fechas.
  - `routes/`, `services/`, `auth/`, `push/`, `ai/`: lógica de negocio y rutas.
  - `push/FcmClient.kt` + `push/FcmService.kt`: contrato de envío y cliente FCM HTTP v1 con OAuth2 (JWT RS256 firmado con la cuenta de servicio). `push/NotificacionService.kt` arma los mensajes, deduplica en `notificaciones_enviadas`, segmenta por rol y limpia tokens inválidos.
- `composeApp/src/commonMain/kotlin/comedorapp/`
  - `App.kt` + `ui/`: UI Compose y estado de la app.
  - `data/remote`, `data/repository`: cliente Ktor y repositorio.
  - `data/local`: Room KMP.
  - `push/`: `PushManager` (expect/actual) y `PushRouter`; cámara/QR y GPS viven en `sensors/`.
- `androidApp/`: app Android (launcher). Contiene `AndroidManifest.xml`, recursos, `BuildConfig` y el `Application`.
- `server/src/main/resources/static/panel/`: panel web (HTML + CSS + módulos ES): `app.js` (sesión/login/layout), `api.js` (cliente fetch), `ui.js` (DOM seguro y formatos) y `views/` (pedidos, menú, promociones, resumen).
- `Dockerfile` y `.dockerignore`: build multi-etapa del backend para Railway.
- `docs/`: documentación técnica, API, despliegue y guion de demo.

## Flujo de un pedido con promociones (extremo a extremo, para defensa oral)
1. El empleado crea o edita una promoción en **Panel → Promociones** eligiendo productos componentes con búsqueda y cantidades; el formulario calcula el precio normal y exige `0 < precioCombo <= precioNormal`.
2. El backend guarda la promoción y reemplaza sus componentes en `promocion_productos`. `GET /promociones` devuelve componentes, precio normal y ahorro.
3. En la app, el estudiante toca una tarjeta del carrusel de **Promociones** en Menú, ve la hoja con productos incluidos, precios y ahorro, y pulsa **Agregar al carrito**. La app valida activa/vigencia/stock y muestra mensajes claros si falla.
4. El carrito muestra el combo como **una línea** con sus componentes, cantidad editable y subtotal al precio del combo; `Realizar pedido` envía `items` y `promociones`.
5. El servidor valida la promoción (activa, vigente, con componentes disponibles y stock suficiente), descuenta el stock de cada componente por la cantidad de combos, calcula el total con el precio del combo y guarda los componentes en `pedido_productos` y la relación/precio histórico en `pedido_promociones`.
6. `GET /pedidos` y el panel/empleado muestran `"Combo … x1 — $precio"` con sus componentes; el tiempo estimado es el máximo de los componentes. Si el pedido se cancela, el stock de todos los productos (incluidos los de combos) se devuelve desde `pedido_productos`. Los pedidos antiguos sin combos siguen mostrando sus `items` igual que antes.

## Flujo de un pedido (extremo a extremo, objetivo)
1. Estudiante inicia sesión (JWT) y consulta menú (`GET /productos`).
2. Crea pedido (`POST /pedidos`) -> estado `PENDIENTE_CONFIRMACION`. El backend registra `PEDIDO_CREADO` y envía push "¿Vas por él? Confirma en 5 minutos" al estudiante.
3. El estudiante confirma (`POST /pedidos/{id}/confirmar`) desde la app o tocando la notificación. El backend notifica a los empleados (`PEDIDO_CONFIRMADO`, "Nuevo pedido #N").
4. Empleado ve pedido y avanza estados: `EN_PREPARACION` -> `LISTO`.
5. Al estar `LISTO` se define `limiteRecogida`; el backend envía `PEDIDO_LISTO`, programa la expiración y, cuando faltan ≤5 min, envía `RECORDATORIO_RECOGIDA` (una sola vez).
6. Estudiante llega y muestra QR / pulsa "Ya llegué" (GPS validado en servidor, radio configurable). Empleado escanea el QR con la cámara o ingresa el código manual y el pedido pasa a `ENTREGADO`.
7. Si no se recoge a tiempo, el job marca `NO_RECOGIDO`, registra incumplimiento y envía `PEDIDO_NO_RECOGIDO` con el efecto en reputación. Si no confirma a tiempo, se cancela, registra incumplimiento y envía `PEDIDO_CANCELADO`.

## Decisiones técnicas
- **MySQL + Exposed + HikariCP**: cumple stack requerido y permite migrar fácil a Railway.
- **Esquema por código (`SchemaUtils.create`)**: simple para examen; en producción se recomendaría migraciones.
- **Seed idempotente**: facilita pruebas locales repetibles.
- **H2 en tests**: valida esquema/seed sin depender de MySQL instalado.
- **`shared` como KMP**: expone targets Android y JVM; los DTOs los consumen servidor y app.
- **`composeApp` con targets Android + Desktop**: la misma UI/lógica corre en ambos; `androidApp` es el launcher Android delgado para evitar mezclar el plugin de aplicación con KMP en un solo módulo.
- **Build `serverOnly` para Docker:** `-PserverOnly=true` hace que `settings.gradle.kts` no incluya `composeApp`/`androidApp` y que `shared` no aplique el plugin Android. Así `:server` se compila sin Android SDK; el build normal de Android Studio conserva los módulos Android.
- **Tiempo en UTC:** las columnas `datetime` guardan hora UTC "de pared"; al serializar se agrega `Z`. El cliente muestra en su zona local y el servidor calcula `confirmacionExpiraEn`/`limiteRecogida`. Los jobs comparan siempre contra `ahoraUtc()`.
- **Fat jar + JRE 21:** el Dockerfile construye `server-all.jar` con `buildFatJar` y lo ejecuta con `java -jar`, escuchando en `0.0.0.0` y `PORT`.
- **FCM HTTP v1 sin SDK de Google:** el backend firma el JWT RS256 con `java.security` y lo intercambia por un access token OAuth2; así evita agregar dependencias de Google Auth al servidor. La cuenta de servicio se lee de `FCM_SERVICE_ACCOUNT_JSON` (ruta local o JSON completo en Railway).
- **Push desacoplado del pedido:** `PedidoNotificaciones`/`SinNotificaciones` permiten probar la lógica con un `FcmClient` simulado y mantener el servidor operativo sin credenciales. Los envíos reales se lanzan en un `CoroutineScope` de fondo.
- **Deduplicación en BD:** `notificaciones_enviadas` (`pedido_id` + `tipo`, índice único) evita repetir avisos si un job o una transición se reintenta. No se modificaron columnas de tablas existentes ni se requiere `DB_RESET` para crear la tabla.
- **Haversine compartido (`shared/Geo.kt`):** una sola implementación (radio terrestre 6 371 000 m) para servidor, app y tests. El cliente solo muestra una distancia aproximada; la autoridad es el servidor.
- **Tabla `llegadas` nueva:** índice único en `pedidoId`; se crea con `SchemaUtils.create` sin tocar columnas de tablas existentes. Una llegada por pedido, idempotente ante reintentos.
- **Tablas `promocion_productos` y `pedido_promociones` nuevas:** almacenan los componentes de cada combo y los combos de cada pedido con su precio histórico, sin cambiar columnas existentes ni requerir `DB_RESET`; se crean solas con `SchemaUtils.create` y el backfill de componentes demo es idempotente al arrancar.
- **Cámara sin Play Services para el modelo:** ML Kit Barcode Scanning empaquetado (`com.google.mlkit:barcode-scanning`) evita depender de la descarga del modelo en el dispositivo. CameraX 1.4.2 administra la vista previa y el ciclo de vida; el analyzer se limpia al salir.
- **Ubicación puntual, no rastreo:** `getCurrentLocation` con prioridad alta y un solo resultado; no se usan actualizaciones continuas ni se guarda un historial de recorrido. El permiso se pide solo al pulsar "Ya llegué".
- **Modo empleado sin Room:** la lista y el detalle del empleado son siempre online (API) con polling para reflejar pedidos nuevos; así se evita mostrar datos obsoletos de otros estudiantes en el dispositivo del empleado.
- **Google Services condicional:** el plugin de Android solo se aplica si existe `androidApp/google-services.json`; así el build no depende de un archivo git-ignored y `-PserverOnly=true` sigue compilando solo `shared` + `server`.

## Nota de entorno (Fase 0, Android Studio Panda 4)
- Versiones actuales en el repo (`gradle/libs.versions.toml`): Kotlin `2.1.10`, AGP `8.13.2`, Gradle `8.14.3`, Compose Multiplatform `1.7.3`, Ktor `3.1.1`, Room `2.7.1`, KSP `2.1.10-1.0.31`, Navigation Compose (JetBrains) `2.8.0-alpha10`, etc. Estas fueron elegidas como base del proyecto existente; **debes verificar compatibilidad con Android Studio Panda 4** al abrir el proyecto (Sync). Si Panda 4 exige otra combinación, actualizar aquí y en `libs.versions.toml` en la fase correspondiente, registrando el motivo.
- **Decisión API 37:** se compila contra API 36.1 y se ejecuta en emulador API 37. Apuntar `targetSdk = 37` requeriría AGP 9.5 + Gradle 9.6 + Kotlin 2.2+, un salto demasiado grande para esta fase; se documenta y se mantiene AGP 8.13.2.
- Requisito manual Firebase: proyecto de Firebase del equipo. Colocar `google-services.json` en `androidApp/google-services.json` (no versionado); el plugin se aplica solo si el archivo existe. El backend usa FCM HTTP v1 con credencial desde `FCM_SERVICE_ACCOUNT_JSON` (ruta local o contenido JSON en Railway).

## Pendientes próximos
- Despliegue: completar el servicio en Railway y definir `baseUrlRelease` con la URL final.
- Fase 7: chat, reseñas y asistente IA.
- Endurecer cifrado de token en Desktop (hoy solo Android usa Keystore; Desktop es entorno de pruebas).
