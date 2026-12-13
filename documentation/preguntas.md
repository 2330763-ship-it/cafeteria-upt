# Preguntas probables sobre el código - ComedorApp

> Respuestas breves basadas en el repositorio actual. La ruta indica dónde está
> implementado para poder abrirlo durante la defensa.

## Backend y seguridad

### 1. ¿Cómo se generan y validan los JWT?
`auth/JwtConfig.kt` firma con HMAC usando `JWT_SECRET`, emisor, audiencia y realm del
entorno. El token incluye los claims `userId` y `rol`; `Application.configureSecurity`
instala la autenticación `auth-jwt` y valida esos claims en cada petición.

### 2. ¿Dónde se comprueba el rol?
`auth/AuthContext.kt`: `requireAuthUser()` obtiene el `JWTPrincipal` y
`requireRole(Rol.EMPLEADO)` lanza `403` si no coincide. Las rutas de empleado y panel lo
usan; el cliente nunca es la única barrera.

### 3. ¿Cómo se limitan los intentos de login?
`auth/LoginRateLimiter.kt`: ventanas de 60 s con máximo 5 fallos por correo y por IP.
`routes/AuthRoutes.kt` llama a `verificarPermitido` antes de autenticar y registra el
fallo solo si el servicio devuelve `401`; responde `429 LOGIN_RATE_LIMIT`. El panel usa
el mismo endpoint, así que queda cubierto.

### 4. ¿Cómo se actualizan las contraseñas demo sin DB_RESET?
`db/Seed.kt` (`actualizarPasswordsDeDemo`) recibe `EMPLEADO_PASSWORD` y
`ESTUDIANTE_PASSWORD`, verifica si el hash ya coincide y solo actualiza los correos del
seed. `Application.configureDatabase` lo llama al arrancar; es idempotente y nunca
imprime las contraseñas.

### 5. ¿Qué pasa con DB_RESET en producción?
`config/Entorno.kt` detecta `APP_ENV=production` o `RAILWAY_ENVIRONMENT`.
`Application.configureDatabase` rechaza `DB_RESET=true` con un error claro y no borra
nada. En desarrollo local el reset sigue disponible para pruebas.

### 6. ¿Cómo está configurado CORS?
`Application.configureCors` ya no usa `anyHost()`: la app móvil y el panel son del mismo
origen. Solo abre hosts adicionales listados en `CORS_ALLOWED_ORIGINS`.

### 7. ¿Cómo se evita filtrar contraseñas, tokens o cuerpos de login en logs?
`AuthService` no registra credenciales; `CallLogging` registra método/ruta/estado, no el
cuerpo. Los errores de FCM/Gemini registran estado o tipo de error, nunca la llave ni el
payload de autenticación. Las contraseñas demo solo se mencionan por nombre de variable.

## Pedidos y reglas de negocio

### 8. ¿Dónde está la máquina de estados?
`services/PedidoService.kt`: `validarTransicion` define las transiciones válidas y
`cambiarEstado` las aplica. Al pasar a `LISTO` fija `limiteRecogida`; a `ENTREGADO`,
`entregadoEn`; a `CANCELADO` devuelve stock.

### 9. ¿Cómo se evita que dos empleados cambien el estado a la vez?
La lectura del pedido y la actualización ocurren dentro de la misma transacción Exposed
(`dbQuery`), y `validarTransicion` usa el estado actual de la fila. Si el estado ya
cambió, la transición deja de ser válida y se responde `409`.

### 10. ¿Cómo funciona la reputación?
`services/ReputacionService.kt`: cuenta incumplimientos de los últimos 30 días.
1.º = `ADVERTIDO`; 2.º = `RESTRINGIDO` 7 días; 3.º = `SOLO_PRESENCIAL`. Al no haber
incumplimientos recientes vuelve a `NORMAL`. `PedidoService.crearPedido` llama a
`asegurarPuedePedir`.

### 11. ¿Qué hacen los jobs periódicos?
`jobs/PedidosJobs.kt` lanza un ciclo cada 30 s que cancela pendientes sin confirmar,
envía recordatorios cuando faltan ≤5 min y marca `NO_RECOGIDO` al vencer el límite de
recogida.

### 12. ¿Cómo se calcula la llegada por GPS?
`shared/Geo.kt` implementa Haversine; `PedidoService.marcarLlegue` valida dueño, estado
(`EN_PREPARACION`/`LISTO`) y distancia contra `CAFETERIA_LAT/LNG/RADIUS_METERS`. Fuera
del radio responde `422 FUERA_DE_RANGO`. El cliente solo muestra la distancia.

### 13. ¿Cómo se genera y valida el QR?
`PedidoService.crearPedido` genera `PED-<UUID>` y lo guarda. `validarQr` busca por
`codigoQr`, exige rol de empleado y estado válido, y marca `ENTREGADO`. Errores:
`QR_NOT_FOUND`, `ALREADY_DELIVERED`, `INVALID_STATE`.

### 14. ¿Cómo se calculan los números del resumen del día?
`PedidoService.resumenDelDia`: calcula el inicio/fin del día en
`America/Mexico_City`, filtra por `creadoEn`/`entregadoEn` y suma en efectivo, cuenta
entregados/no recogidos y promedia minutos entre confirmación y entrega.

## Chat, reseñas y asistente

### 15. ¿Qué reglas tiene el chat?
`services/ChatService.kt`: solo dueño o empleado; texto no vacío, ≤300, sin HTML ni
caracteres de control; 1 mensaje/segundo por usuario; escritura solo en estados activos
(`409 CHAT_CLOSED` después). Lee y marca leído en `mensajes_leidos`.

### 16. ¿Cómo se calcula la insignia de no leídos?
`ChatUnread.contarEnTx` (en `ChatService.kt`) compara el último mensaje del pedido con
`mensajes_leidos.ultimo_mensaje_id` y cuenta los de la otra parte. `PedidoService`
expone `mensajesNoLeidos` en `PedidoDto`.

### 17. ¿Cómo se calcula el promedio de reseñas sin columnas nuevas?
`services/MenuService.kt` usa `ResenasTable.calificacion.avg()` y `count()` agrupados
por producto. `crearResena` valida pedido `ENTREGADO`, calificación 1–5 y comentario
≤300, y hace upsert por `(producto_id, usuario_id)`.

### 18. ¿Cómo se arma el prompt del asistente?
`services/AsistenteService.kt` consulta el menú real y los pedidos activos, y construye
el prompt con reglas (efectivo, 5/30 min, reputación, tiempos) e instrucciones de
seguridad. El cliente nunca envía el prompt.

### 19. ¿Cómo se protege la llave de Gemini?
`ai/LlmClient.kt` (`GeminiLlmClient`) la envía en el header `x-goog-api-key`, nunca en la
URL ni en logs; usa timeout de 20 s y traduce 401/403, 404, 429 y red a errores claros.
Sin `LLM_API_KEY` se usa `SinConfigurarLlm` y el endpoint responde `503`.

### 20. ¿Cómo se evita que el asistente invente productos?
El prompt prohíbe inventar y el servidor descarta ids inexistentes o no disponibles
(`validarSugerencias`). Si la respuesta no es el JSON esperado, devuelve texto plano sin
sugerencias.

## Base de datos y servidor

### 21. ¿Cómo se crea el esquema?
`db/DatabaseFactory.kt` usa `SchemaUtils.create` con las tablas de `db/tables/Tables.kt`
al iniciar. No hay migraciones formales: es un esquema por código pensado para el
proyecto; en producción no se usa `DB_RESET`.

### 22. ¿Por qué los precios se guardan en el pedido?
`pedido_productos.precio` guarda el precio histórico al crear el pedido, para que un
cambio posterior del menú no altere el total de pedidos anteriores
(`PedidoService.crearPedido`).

### 23. ¿Cómo se envían las notificaciones push?
`push/FcmService.kt` obtiene un token OAuth2 con la cuenta de servicio y llama a FCM
HTTP v1. `push/NotificacionService.kt` arma los mensajes por evento, deduplica con
`notificaciones_enviadas` y segmenta por rol; los envíos corren en segundo plano.

### 24. ¿Cómo se sirve el panel sin otro servidor?
`routes/PanelRoutes.kt` usa `staticResources("/panel", "static/panel")`; los archivos se
empaquetan en el jar. Un plugin agrega CSP, `X-Content-Type-Options`, `X-Frame-Options`,
`Referrer-Policy` y `Permissions-Policy` solo a `/panel`.

## App móvil

### 25. ¿Cómo funciona el offline-first?
`data/repository/ComedorRepository.kt` observa Room (Flows) para la UI y refresca desde
la API; si falla la red devuelve `SyncResult.SinConexion` y se conservan los datos.
Las escrituras (pedido, chat, reseñas, asistente) requieren conexión.

### 26. ¿Qué resuelve `expect/actual`?
`platform/HttpClientFactory.kt`, `TokenStore.kt`, `push/PushManager.kt`,
`sensors/QrScanner.kt`, `sensors/LocationProvider.kt` y `ui/components/QrCode.kt` tienen
contratos comunes y `actual` Android/Desktop. Desktop usa stubs inertes para compilar.

### 27. ¿Cómo se inyectan dependencias?
`di/AppModule.kt` (Koin) crea la base Room, DataStore, `ApiService`, repositorio,
`ComedorViewModel`, push y sensores. `ComedorApplication` inicializa Koin con la URL de
`BuildConfig.API_BASE_URL`.

### 28. ¿Dónde está el polling?
`ui/ComedorViewModel.kt`: pedido cada 5 s mientras la pantalla está abierta, lista de
empleado cada ~10 s, chat cada 4 s solo con el diálogo abierto. Los jobs se cancelan al
salir o cerrar sesión.

### 29. ¿Cómo se inserta texto sin XSS en el panel?
`static/panel/js/ui.js` crea nodos con `document.createElement` y asigna `textContent`;
las vistas usan `h()`. No se usa HTML crudo con datos de usuarios; `git grep innerHTML`
en el panel no devuelve coincidencias.

### 30. ¿Cómo se protege el token en la app y en el panel?
En Android se cifra en reposo con Android Keystore (`TokenCipher.android.kt`) y DataStore.
En el panel se guarda en `sessionStorage` (se borra al cerrar la pestaña) y un `401`
cierra la sesión. Nunca se guardan contraseñas.

### 31. ¿Cómo se configura el APK de demo?
`androidApp/build.gradle.kts`: `versionName 1.0.0`, build type `demo` con
`API_BASE_URL=https://cafeteria-upt-production.up.railway.app`, firmado con la llave de
depuración y `matchingFallbacks` a `debug`. Se genera con
`./gradlew :androidApp:assembleDemo`.

### 32. ¿Cómo se manejan los errores y timeouts en la app?
`ApiService` traduce códigos HTTP a mensajes en español y `NETWORK` para fallos de red;
`HttpClientFactory.kt` instala `HttpTimeout` (20 s de petición/socket, 10 s de conexión).
Las pantallas muestran carga, vacío, error y reintento (`ui/components/StateViews.kt`).
