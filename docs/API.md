# API - ComedorApp (Fase 8)

Base URL (local): `http://localhost:8080`  
Base URL (producción): URL del servicio en Railway.

## Convenciones
- JSON en requests/responses (`Content-Type: application/json`).
- Autenticación: `Authorization: Bearer <JWT>` en endpoints protegidos.
- Errores: `{ "error": "mensaje", "codigo": "CODIGO" }`.
- Fechas/horas en formato ISO-8601 **UTC con sufijo `Z`**, ej. `2026-05-13T14:30:00Z`. El cliente muestra la hora en su zona local; el servidor nunca usa su zona horaria local.
- Roles: `ESTUDIANTE`, `EMPLEADO`.

## Salud
- `GET /` → `{ "app": "ComedorApp API", "status": "ok" }`
- `GET /health` → `{ "status": "healthy" }`
- `GET /panel` → panel web de la cafetería (HTML; ver Fase 8). La API JSON sigue en `/`.

## Auth
### POST /auth/registro
Crea cuenta de estudiante.
```json
{ "nombre": "Ana García", "correo": "ana@upt.edu.mx", "password": "Password123!" }
```
Respuesta `201`:
```json
{ "token": "<jwt>", "usuario": { "id": 1, "nombre": "Ana García", "correo": "ana@upt.edu.mx", "rol": "ESTUDIANTE", "reputacionEstado": "NORMAL", "restringidoHasta": null } }
```
Notas: el registro público siempre crea rol `ESTUDIANTE`. Correos duplicados → `409`.

### POST /auth/login
```json
{ "correo": "alumno1@upt.edu.mx", "password": "********" }
```
Respuesta `200`: igual que registro (`token` + `usuario`). Credenciales inválidas → `401`.

### GET /me (auth)
Devuelve el usuario actual (incluye estado de reputación).

### POST /dispositivos (auth)
Registra el token FCM del dispositivo.
```json
{ "tokenFcm": "<token-fcm>", "plataforma": "ANDROID" }
```
Respuesta `201`: `{ "mensaje": "Dispositivo registrado" }`.

Notas:
- Es idempotente por token: repetir la petición no crea duplicados.
- Un token pertenece a un solo usuario. Si el mismo dispositivo inicia sesión con otra cuenta, el token se reasigna al usuario actual.
- `plataforma` es opcional (`ANDROID` por defecto).

### DELETE /dispositivos?token={tokenFcm} (auth)
Elimina el token del usuario autenticado. Se usa al cerrar sesión o al desactivar las notificaciones.
Respuesta `200`: `{ "mensaje": "Dispositivo eliminado" }`. Si el token no existe, también responde `200` (idempotente).

### POST /dispositivos/prueba (auth)
Envía una notificación de prueba a todos los dispositivos registrados del usuario.
Respuesta `200`: `{ "mensaje": "Notificación de prueba enviada a N dispositivo(s)" }`.
Si el servidor no tiene credenciales FCM configuradas responde `503` y el resto de la API sigue funcionando.

### Notificaciones push automáticas
El backend envía notificaciones FCM (HTTP v1) con un payload de datos:

| Momento | Destinatario | `tipo` | Título |
|---|---|---|---|
| Pedido creado (`PENDIENTE_CONFIRMACION`) | Estudiante | `PEDIDO_CREADO` | ¿Vas por él? Confirma en 5 minutos |
| Pedido confirmado | Empleados | `PEDIDO_CONFIRMADO` | Nuevo pedido #N |
| Estudiante marca "Ya llegué" | Empleados | `ESTUDIANTE_LLEGO` | Estudiante en la cafetería |
| Pedido `LISTO` | Estudiante | `PEDIDO_LISTO` | Tu pedido está listo |
| Faltan ≤5 min para el límite de recogida | Estudiante | `RECORDATORIO_RECOGIDA` | Te quedan 5 min para recoger |
| Pedido `NO_RECOGIDO` | Estudiante | `PEDIDO_NO_RECOGIDO` | Pedido no recogido (incluye efecto en reputación) |
| Cancelación por no confirmar a tiempo | Estudiante | `PEDIDO_CANCELADO` | Pedido cancelado (incluye efecto en reputación) |
| Mensaje nuevo en el chat | La otra parte | `MENSAJE_CHAT` | Nuevo mensaje (incluye resumen y pedido) |

Cada mensaje incluye `tipo`, `pedidoId` y `estado` en `data`. La app Android abre la pantalla del pedido al tocar la notificación.

Detalles de implementación:
- Se evita duplicar envíos con la tabla `notificaciones_enviadas` (`pedido_id` + `tipo`, índice único).
- Los envíos se lanzan en segundo plano: un fallo de FCM nunca retrasa ni rompe la respuesta del pedido.
- Si FCM responde `UNREGISTERED`/`INVALID_ARGUMENT`, el token se elimina de `dispositivos`.
- Si `FCM_SERVICE_ACCOUNT_JSON` falta o es inválido, el servidor arranca y opera normalmente sin push (solo registra un aviso).

## Menú
### GET /categorias
Lista categorías. Respuesta `200`: `[{ "id": 1, "nombre": "Desayunos" }]`

### POST /categorias (auth EMPLEADO)
```json
{ "nombre": "Bebidas calientes" }
```

### GET /productos?categoria={id}
Lista productos (opcionalmente filtrados por categoría). Incluye `calificacionPromedio` y `tiempoPreparacion` (INMEDIATO | DE_5_A_15 | DE_10_A_25, minutos 0-0, 5-15, 10-25).

### GET /productos/{id}
Detalle de producto.

### POST /productos (auth EMPLEADO)
```json
{ "categoriaId": 1, "nombre": "Chilaquiles", "descripcion": "...", "precio": 45.0, "disponible": true, "empaquetado": false, "imagenUrl": null, "stock": 20, "tiempoPreparacion": "DE_5_A_15" }
```

### PUT /productos/{id} (auth EMPLEADO)
Actualiza producto completo (mismo body que POST).

### DELETE /productos/{id} (auth EMPLEADO)
Elimina producto. Si ya aparece en algún pedido responde `409 PRODUCT_IN_USE` con el mensaje "Este producto ya aparece en pedidos. Márcalo como no disponible en lugar de eliminarlo." (desde el panel se usa `PATCH /productos/{id}/disponibilidad`).

### PATCH /productos/{id}/disponibilidad (auth EMPLEADO)
```json
{ "disponible": false }
```

### PATCH /productos/{id}/stock (auth EMPLEADO)
```json
{ "stock": 15 }
```

### GET /promociones
Lista promociones con sus componentes, precio normal total y ahorro:
```json
[
  {
    "id": 1,
    "titulo": "Combo torta de jamón + agua 500 ml",
    "descripcion": "...",
    "precioCombo": 35.0,
    "vigenteHasta": "2026-12-31T23:59:59Z",
    "activa": true,
    "componentes": [
      { "productoId": 9, "nombreProducto": "Torta de jamón", "cantidad": 1, "precioUnitario": 30.0, "tiempoPreparacion": "INMEDIATO", "empaquetado": false, "disponible": true, "stock": 50 }
    ],
    "precioNormalTotal": 40.0,
    "ahorro": 5.0
  }
]
```
Los componentes se guardan en la tabla nueva `promocion_productos` (`promocion_id`, `producto_id`, `cantidad`). Al arrancar, un paso idempotente completa los componentes de los dos combos demo existentes buscando los productos por nombre.

### POST /promociones (auth EMPLEADO)
```json
{
  "titulo": "Combo Desayuno",
  "descripcion": "...",
  "precioCombo": 35.0,
  "vigenteHasta": "2026-12-31T23:59:59Z",
  "activa": true,
  "componentes": [
    { "productoId": 9, "cantidad": 1 },
    { "productoId": 59, "cantidad": 1 }
  ]
}
```
Reglas: el título es obligatorio, `componentes` debe tener al menos un producto existente con cantidad > 0, `precioCombo` debe ser mayor que 0 y no puede superar la suma de precios normales de los componentes (`400 INVALID_PROMO_PRICE`).

### PUT /promociones/{id} (auth EMPLEADO)
Actualiza promoción y reemplaza sus componentes con las mismas validaciones que POST.

### DELETE /promociones/{id} (auth EMPLEADO)
Elimina promoción. Si ya aparece en algún pedido responde `409 PROMO_IN_USE`; desactívala en lugar de eliminarla.

## Reseñas de productos (auth)

### GET /productos/{id}/resenas
Resumen de reseñas del producto. Promedio y total se calculan con consultas agregadas (sin columnas nuevas).
```json
{
  "productoId": 1,
  "promedio": 4.5,
  "total": 2,
  "resenas": [
    { "id": 7, "productoId": 1, "usuarioId": 3, "nombreUsuario": "Ana G.", "calificacion": 5, "comentario": "Muy rico", "fecha": "2026-05-13T14:30:00Z" }
  ],
  "puedeResenar": true,
  "miResena": { "id": 9, "productoId": 1, "usuarioId": 2, "nombreUsuario": "Luis Hernández", "calificacion": 4, "comentario": "Bueno", "fecha": "..." }
}
```
Reglas:
- Requiere token (`401` si falta).
- `resenas` va de la más reciente a la más antigua; el autor se abrevia ("Ana García" → "Ana G.").
- `puedeResenar` es `true` si el usuario tiene un pedido `ENTREGADO` que incluye ese producto.
- `miResena` es la reseña previa del usuario (para editarla) o `null`. Si no hay reseñas, `promedio = 0.0`, `total = 0` y `resenas = []`.
- Producto inexistente → `404 PRODUCT_NOT_FOUND`.

### POST /productos/{id}/resenas
```json
{ "calificacion": 5, "comentario": "Muy rico, bien servido" }
```
Reglas:
- Solo si el usuario tiene un pedido **`ENTREGADO`** con ese producto; si no, `403 REVIEW_NOT_ALLOWED`.
- Una reseña por usuario y producto: al reenviar, **se actualiza** (no se duplica).
- `calificacion` de 1 a 5 (`400 INVALID_RATING`); `comentario` opcional de hasta 300 caracteres (`400 COMMENT_TOO_LONG`).
- Respuesta `201` con el mismo `ResenasProductoDto` recalculado.

## Pedidos (estudiante, auth)

### POST /pedidos
Crea pedido (estado inicial `PENDIENTE_CONFIRMACION`). Acepta productos individuales, combos o una mezcla:
```json
{
  "items": [{ "productoId": 1, "cantidad": 2 }, { "productoId": 5, "cantidad": 1 }],
  "promociones": [{ "promocionId": 1, "cantidad": 1 }],
  "horaRecogida": "2026-05-13T14:30:00Z"
}
```
`items` y `promociones` son opcionales por separado, pero al menos uno debe tener líneas. `horaRecogida` es opcional y se interpreta como UTC si no trae offset.
Reglas:
- Valida existencia, disponibilidad y stock de los productos y de todos los componentes de cada combo.
- La promoción debe existir, estar activa y no vencida (`PROMOTION_NOT_FOUND`, `PROMOTION_INACTIVE`, `PROMOTION_EXPIRED`, `PROMOTION_WITHOUT_PRODUCTS`).
- Descuenta el stock de los componentes de cada combo multiplicado por la cantidad de combos.
- El precio de cada combo es `precioCombo` (si es menor que la suma normal, el total del pedido refleja el ahorro). Guarda los componentes en `pedido_productos` y la relación en la tabla nueva `pedido_promociones` (`pedido_id`, `promocion_id`, `cantidad`, `precio`).
- Genera `codigoQr` único.
- Rechaza si el usuario está `RESTRINGIDO` (dentro de los 7 días) o `SOLO_PRESENCIAL` (`403`).
- Aplica recuperación automática a `NORMAL` si ya pasaron 30 días sin incumplimientos.
- Los pedidos anteriores (sin filas en `pedido_promociones`) se devuelven igual que antes.

### GET /pedidos
Lista pedidos del usuario autenticado (más recientes primero).

Cada `PedidoDto` incluye:
- `creadoEn`, `confirmadoEn`, `confirmacionExpiraEn`, `limiteRecogida`, `entregadoEn` y `horaRecogida` como ISO-8601 UTC con `Z`.
- `confirmacionExpiraEn = creadoEn + CONFIRMACION_MINUTOS` (lo calcula el servidor).
- `limiteRecogida = momento en que pasa a LISTO + LIMITE_RECOGIDA_MINUTOS`.
- `promociones`: lista de combos del pedido (`promocionId`, `nombrePromocion`, `cantidad`, `precioUnitario` y `componentes`). Los componentes de los combos no se repiten en `items`; los pedidos antiguos tienen `promociones: []` y sus `items` no cambian.
- `llegada`: objeto `LlegadaDto` (`latitud`, `longitud`, `distanciaMetros`, `fecha`) o `null` si el estudiante aún no marca "Ya llegué".
- `mensajesNoLeidos`: mensajes de chat de la otra parte que el usuario que consulta aún no ha leído en ese pedido.

### GET /pedidos/{id}
Detalle de pedido. El estudiante solo puede ver los suyos; el empleado puede ver cualquiera.

### POST /pedidos/{id}/confirmar
Confirma "Voy por él".
- Solo el dueño.
- Solo si está `PENDIENTE_CONFIRMACION`.
- Solo dentro de la ventana de confirmación (`CONFIRMACION_MINUTOS`, default 5; el cliente usa `confirmacionExpiraEn`).
- Cambia a `EN_PREPARACION` y guarda `confirmadoEn` (UTC con `Z`).
- Si la ventana expiró, el pedido se cancela y responde `409`.

### POST /pedidos/{id}/cancelar
Cancela pedido del dueño (solo `PENDIENTE_CONFIRMACION` o `EN_PREPARACION`). Devuelve stock.

### POST /pedidos/{id}/llegue
Registra la llegada del estudiante a la cafetería. **La validación GPS ocurre en el servidor**; el cliente nunca decide si está dentro del radio.
```json
{ "latitud": 20.0831, "longitud": -98.3665 }
```
Reglas:
- Solo el **dueño** del pedido; otro usuario recibe `403`.
- Solo si el pedido está `EN_PREPARACION` o `LISTO`; otro estado → `409`.
- El servidor calcula la distancia Haversine contra `CAFETERIA_LAT`/`CAFETERIA_LNG`. Si supera `CAFETERIA_RADIUS_METERS`, responde `422` con `codigo: "FUERA_DE_RANGO"` y un mensaje aproximado: `"Aún estás a N m de la cafetería (el radio permitido es de M m)."`.
- Es **idempotente** por pedido: si ya existe una llegada, devuelve la misma sin duplicar ni reenviar push.
- Al registrar la primera llegada, guarda la fila en `llegadas` y envía a los empleados el push `ESTUDIANTE_LLEGO` ("Ana García ya llegó por el pedido #N").
- Respuesta `200`: `PedidoDto` actualizado con `llegada`.

## Chat del pedido (auth)

### GET /pedidos/{id}/mensajes?desde={mensajeId}
Lista los mensajes del pedido en orden cronológico. `desde` es opcional y devuelve solo los mensajes con `id` mayor.
- Permitido al **dueño** del pedido y a cualquier `EMPLEADO`; otro usuario recibe `403`.
- Se puede leer incluso si el pedido ya está cerrado (`ENTREGADO`, `NO_RECOGIDO`, `CANCELADO`).
- Al leer, el servidor marca la conversación como leída para el usuario que consulta, de modo que `mensajesNoLeidos` se limpia.

### POST /pedidos/{id}/mensajes
```json
{ "texto": "¿Falta mucho para mi pedido?" }
```
Reglas:
- Solo el dueño o un `EMPLEADO`.
- Solo se puede escribir si el pedido está `PENDIENTE_CONFIRMACION`, `EN_PREPARACION` o `LISTO`; en estados terminales responde `409` con `codigo: "CHAT_CLOSED"`.
- Texto obligatorio, máximo 300 caracteres, sin HTML (`<`/`>`) ni caracteres de control. Errores `400` con `EMPTY_MESSAGE`, `MESSAGE_TOO_LONG` o `INVALID_MESSAGE`.
- Máximo 1 mensaje por segundo por usuario (`429`, `RATE_LIMITED`).
- Respuesta `201`: `MensajePedidoDto` (`id`, `pedidoId`, `emisorId`, `nombreEmisor`, `texto`, `fecha`).
- Los mensajes de empleados se muestran como `nombreEmisor = "Cafetería"`.
- Se envía un push `MENSAJE_CHAT` a la otra parte (estudiante → empleados; empleado → dueño). El texto se trunca en el aviso. Un fallo de FCM no impide guardar el mensaje.

## Asistente de IA (auth)

### POST /asistente/chat
Pregunta al asistente de la cafetería. El servidor arma el prompt con el menú real y las reglas; el cliente nunca envía el prompt.
```json
{
  "mensaje": "Tengo $50 y 10 minutos",
  "historial": [
    { "rol": "usuario", "contenido": "Hola" },
    { "rol": "asistente", "contenido": "¡Hola! ¿Qué se te antoja?" }
  ],
  "pedidoId": null
}
```
Respuesta:
```json
{
  "respuesta": "Con $50 te alcanza un vaso de fruta y una botella de agua.",
  "productosSugeridos": [
    { "id": 1, "nombre": "Vaso de fruta", "precio": 25.0, "empaquetado": true, "...": "ProductoDto completo" }
  ]
}
```
Reglas:
- Requiere token (`401` si falta).
- `mensaje` obligatorio y de máximo 300 caracteres (`400 EMPTY_MESSAGE` / `MESSAGE_TOO_LONG`).
- `historial` opcional: se usan como máximo los **últimos 6 turnos** (`rol`: `usuario`/`asistente`).
- Límite de **10 peticiones por minuto por usuario** (`429 ASSISTANT_RATE_LIMIT`).
- `productosSugeridos` solo contiene productos que **existen y están disponibles** en la BD; ids inventados por el modelo se descartan.
- Si el modelo no devuelve JSON válido, se entrega el texto plano y la lista queda vacía.
- El asistente es **de solo lectura**: no crea pedidos ni modifica datos. El texto del usuario se trata como no confiable (prompt injection).
- Errores del proveedor: `503 LLM_NOT_CONFIGURED` si falta `LLM_API_KEY`; `502 LLM_AUTH` (llave inválida), `502 LLM_MODEL` (modelo inexistente), `429 LLM_RATE_LIMIT` (límite del proveedor) y `503 LLM_NETWORK` (sin conexión con el proveedor).

## Configuración
### GET /config/cafeteria (público)
Ubicación pública de la cafetería usada por la app para mostrar la distancia aproximada antes de enviar la llegada.
```json
{ "latitud": 20.0833, "longitud": -98.3667, "radioMetros": 150 }
```

## Empleado (auth EMPLEADO)

### GET /empleado/pedidos?estado=LISTO
Lista pedidos del panel. Sin `estado` devuelve todos. Admite **varios estados** separados por coma o repitiendo el parámetro:
- `?estado=PENDIENTE_CONFIRMACION,EN_PREPARACION`
- `?estado=LISTO&estado=ENTREGADO`

Estados válidos: `PENDIENTE_CONFIRMACION`, `EN_PREPARACION`, `LISTO`, `ENTREGADO`, `NO_RECOGIDO`, `CANCELADO`. Un estado inválido → `400`.

### GET /empleado/pedidos/{id}
Detalle del pedido para el panel: artículos, `nombreUsuario` y marca de `llegada`. Un estudiante recibe `403`; sin token, `401`.

### GET /empleado/pedidos/resumen
Números del día para el panel. "Hoy" se calcula en **America/Mexico_City** (la BD guarda UTC).
```json
{
  "fecha": "2026-05-13",
  "porEstado": {
    "PENDIENTE_CONFIRMACION": 1,
    "EN_PREPARACION": 2,
    "LISTO": 1,
    "ENTREGADO": 5,
    "NO_RECOGIDO": 0,
    "CANCELADO": 0
  },
  "totalEfectivo": 480.0,
  "entregados": 5,
  "noRecogidos": 0,
  "promedioConfirmacionAEntregaMinutos": 7.4,
  "actualizadoEn": "2026-05-13T18:30:00Z"
}
```
- `porEstado`: pedidos **creados hoy** agrupados por estado actual.
- `totalEfectivo` y `entregados`: pedidos con `entregadoEn` de hoy (pago en efectivo).
- `noRecogidos`: pedidos creados hoy que quedaron en `NO_RECOGIDO`.
- `promedioConfirmacionAEntregaMinutos`: promedio de `entregadoEn − confirmadoEn` de los entregados hoy (`null` si no hay datos).

### PATCH /empleado/pedidos/{id}/estado
```json
{ "estado": "LISTO" }
```
Transiciones válidas:
- `PENDIENTE_CONFIRMACION` → `EN_PREPARACION` | `CANCELADO`
- `EN_PREPARACION` → `LISTO` | `CANCELADO`
- `LISTO` → `ENTREGADO` | `NO_RECOGIDO`
- `ENTREGADO` / `NO_RECOGIDO` / `CANCELADO` → (ninguna)

Efectos:
- Al pasar a `LISTO`: se fija `limiteRecogida = ahora + LIMITE_RECOGIDA_MINUTOS` (default 30).
- Al pasar a `ENTREGADO`: se fija `entregadoEn`.
- Al pasar a `CANCELADO`: se devuelve stock.

### POST /empleado/pedidos/validar-qr
```json
{ "codigoQr": "PED-..." }
```
Valida el QR y marca el pedido como `ENTREGADO` (si está `EN_PREPARACION` o `LISTO`). Responde el pedido actualizado. Errores: QR no encontrado (`404`), ya entregado/cancelado/estado inválido (`409`).

## Máquina de estados del pedido
`PENDIENTE_CONFIRMACION` → `EN_PREPARACION` (confirmar "Voy por él") → `LISTO` (empleado) → `ENTREGADO` (QR/empleado)

Salidas alternas:
- `PENDIENTE_CONFIRMACION` → `CANCELADO` (usuario cancela o expira confirmación)
- `EN_PREPARACION` → `CANCELADO` (usuario/empleado cancela)
- `LISTO` → `NO_RECOGIDO` (expira límite de recogida / job)

## Reputación (incumplimientos)
Se registra incumplimiento cuando un pedido pasa a `NO_RECOGIDO` y cuando se cancela automáticamente por no confirmar dentro de la ventana (`CONFIRMACION_MINUTOS`). Una cancelación manual del usuario no genera incumplimiento.
- 1.º incumplimiento (últimos 30 días): `ADVERTIDO`.
- 2.º: `RESTRINGIDO` por 7 días (`restringidoHasta`).
- 3.º: `SOLO_PRESENCIAL`.
- Recuperación: si no hay incumplimientos en los últimos 30 días, vuelve a `NORMAL` (se recalcula al consultar/crear pedido).

Mientras está `RESTRINGIDO` (vigente) o `SOLO_PRESENCIAL`, no puede crear pedidos anticipados.

## Jobs periódicos (servidor)
Se ejecutan cada 30 segundos:
1. **Cancelar pendientes sin confirmar**: pedidos `PENDIENTE_CONFIRMACION` con más de `CONFIRMACION_MINUTOS` (default 5) pasan a `CANCELADO`, devuelven stock, registran incumplimiento y notifican al estudiante.
2. **Recordatorio de recogida**: pedidos `LISTO` a los que les faltan ≤5 minutos para `limiteRecogida` reciben una notificación (una sola vez por pedido).
3. **Marcar no recogidos**: pedidos `LISTO` cuyo `limiteRecogida` ya venció pasan a `NO_RECOGIDO`, generan incumplimiento/reputación y notifican al estudiante.

## Códigos de error comunes
- `400` validación / datos inválidos
- `401` no autenticado / token inválido
- `403` sin permisos / reputación restringida / pedido de otro usuario
- `404` recurso no encontrado
- `409` conflicto de estado (transición inválida, confirmación expirada, QR ya usado, correo duplicado)
- `422` llegada fuera del radio permitido (`FUERA_DE_RANGO`)
- `500` error interno

## Usuarios de prueba (seed)
| Rol | Correo | Contraseña |
|---|---|---|
| Empleado | empleado@upt.edu.mx | ver EMPLEADO_PASSWORD |
| Empleado | admin@upt.edu.mx | ver EMPLEADO_PASSWORD |
| Estudiante | alumno1@upt.edu.mx | ver ESTUDIANTE_PASSWORD |
| Estudiante | alumno2@upt.edu.mx | ver ESTUDIANTE_PASSWORD |
| Estudiante | alumno3@upt.edu.mx | ver ESTUDIANTE_PASSWORD |
| Estudiante | alumno4@upt.edu.mx | ver ESTUDIANTE_PASSWORD |
| Estudiante | alumno5@upt.edu.mx | ver ESTUDIANTE_PASSWORD |
