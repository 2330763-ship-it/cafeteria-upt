# API

Base URL (local): `http://localhost:8080`\
Base URL (producción): URL del servicio en Railway.

## Convenciones

* JSON en requests/responses (`Content-Type: application/json`).
* Autenticación: `Authorization: Bearer <JWT>` en endpoints protegidos.
* Errores: `{ "error": "mensaje", "codigo": "CODIGO" }`.
* Fechas/horas en formato ISO-8601 **UTC con sufijo `Z`**, ej. `2026-05-13T14:30:00Z`. El cliente muestra la hora en su zona local; el servidor nunca usa su zona horaria local.
* Roles: `ESTUDIANTE`, `EMPLEADO`.

## Salud

* `GET /` → `{ "app": "ComedorApp API", "status": "ok" }`
* `GET /health` → `{ "status": "healthy" }`

## Auth

### POST /auth/registro

Crea cuenta de estudiante.

```json
{ "nombre": "Ana García", "correo": "ana@upt.edu.mx", "password": "Password123!" }
```

**Respuesta `201`:**

```json
{ "token": "<jwt>", "usuario": { "id": 1, "nombre": "Ana García", "correo": "ana@upt.edu.mx", "rol": "ESTUDIANTE", "reputacionEstado": "NORMAL", "restringidoHasta": null } }
```

El registro público siempre crea rol `ESTUDIANTE`. Correos duplicados → `409`.

### POST /auth/login

```json
{ "correo": "alumno1@upt.edu.mx", "password": "Alumno123!" }
```

**Respuesta `200`:** igual que registro (`token` + `usuario`). Credenciales inválidas → `401`.

### GET /me

Requiere autenticación.

Devuelve el usuario actual, incluyendo estado de reputación.

### POST /dispositivos

Requiere autenticación.

Registra token FCM del dispositivo.

```json
{ "tokenFcm": "<token-fcm>", "plataforma": "ANDROID" }
```

**Respuesta `201`:**

```json
{ "mensaje": "Dispositivo registrado" }
```

Es idempotente por usuario+token.

## Menú

### GET /categorias

Lista categorías.

**Respuesta `200`:**

```json
[{ "id": 1, "nombre": "Desayunos" }]
```

### POST /categorias

Requiere autenticación con rol `EMPLEADO`.

```json
{ "nombre": "Bebidas calientes" }
```

### GET /productos?categoria={id}

Lista productos, opcionalmente filtrados por categoría.

Incluye `calificacionPromedio` y `tiempoPreparacion`:

| Valor        | Minutos |
| ------------ | ------- |
| `INMEDIATO`  | 0-0     |
| `DE_5_A_15`  | 5-15    |
| `DE_10_A_25` | 10-25   |

### GET /productos/{id}

Detalle de producto.

### POST /productos

Requiere autenticación con rol `EMPLEADO`.

```json
{ "categoriaId": 1, "nombre": "Chilaquiles", "descripcion": "...", "precio": 45.0, "disponible": true, "empaquetado": false, "imagenUrl": null, "stock": 20, "tiempoPreparacion": "DE_5_A_15" }
```

### PUT /productos/{id}

Requiere autenticación con rol `EMPLEADO`.

Actualiza producto completo con el mismo body que `POST /productos`.

### DELETE /productos/{id}

Requiere autenticación con rol `EMPLEADO`.

Elimina producto.

### PATCH /productos/{id}/disponibilidad

Requiere autenticación con rol `EMPLEADO`.

```json
{ "disponible": false }
```

### PATCH /productos/{id}/stock

Requiere autenticación con rol `EMPLEADO`.

```json
{ "stock": 15 }
```

### GET /promociones

Lista promociones.

### POST /promociones

Requiere autenticación con rol `EMPLEADO`.

```json
{ "titulo": "Combo Desayuno", "descripcion": "...", "precioCombo": 48.0, "vigenteHasta": "2026-12-31T23:59:59", "activa": true }
```

### PUT /promociones/{id}

Requiere autenticación con rol `EMPLEADO`.

Actualiza promoción.

### DELETE /promociones/{id}

Requiere autenticación con rol `EMPLEADO`.

Elimina promoción.

## Pedidos

Requieren autenticación como estudiante.

### POST /pedidos

Crea pedido con estado inicial `PENDIENTE_CONFIRMACION`.

```json
{
  "items": [{ "productoId": 1, "cantidad": 2 }, { "productoId": 5, "cantidad": 1 }],
  "horaRecogida": "2026-05-13T14:30:00Z"
}
```

`horaRecogida` es opcional y se interpreta como UTC si no trae offset.

Reglas:

* Valida existencia, disponibilidad y stock.
* Calcula total con precios actuales y guarda precio histórico por item.
* Descuenta stock al crear.
* Genera `codigoQr` único.
* Rechaza si el usuario está `RESTRINGIDO` dentro de los 7 días o `SOLO_PRESENCIAL` (`403`).
* Aplica recuperación automática a `NORMAL` si ya pasaron 30 días sin incumplimientos.

### GET /pedidos

Lista pedidos del usuario autenticado, más recientes primero.

Cada `PedidoDto` incluye:

* `creadoEn`
* `confirmadoEn`
* `confirmacionExpiraEn`
* `limiteRecogida`
* `entregadoEn`
* `horaRecogida`

Todos se devuelven como ISO-8601 UTC con `Z`.

* `confirmacionExpiraEn = creadoEn + CONFIRMACION_MINUTOS`, calculado por el servidor.
* `limiteRecogida = momento en que pasa a LISTO + LIMITE_RECOGIDA_MINUTOS`.

### GET /pedidos/{id}

Detalle de pedido.

El estudiante solo puede ver los suyos; el empleado puede ver cualquiera.

### POST /pedidos/{id}/confirmar

Confirma “Voy por él”.

* Solo el dueño.
* Solo si está `PENDIENTE_CONFIRMACION`.
* Solo dentro de la ventana de confirmación (`CONFIRMACION_MINUTOS`, default 5; el cliente usa `confirmacionExpiraEn`).
* Cambia a `EN_PREPARACION` y guarda `confirmadoEn` en UTC con `Z`.
* Si la ventana expiró, el pedido se cancela y responde `409`.

### POST /pedidos/{id}/cancelar

Cancela pedido del dueño.

Solo aplica en estados `PENDIENTE_CONFIRMACION` o `EN_PREPARACION`. Devuelve stock.

### POST /pedidos/{id}/llegue

Marca intención de llegada.

Solo el dueño y el pedido debe estar en estado `LISTO`. La validación GPS real se implementa en Fase 6.

## Empleado

Requiere autenticación con rol `EMPLEADO`.

### GET /empleado/pedidos?estado=LISTO

Lista pedidos.

El filtro por estado es opcional:

* `PENDIENTE_CONFIRMACION`
* `EN_PREPARACION`
* `LISTO`
* `ENTREGADO`
* `NO_RECOGIDO`
* `CANCELADO`

### PATCH /empleado/pedidos/{id}/estado

```json
{ "estado": "LISTO" }
```

Transiciones válidas:

| Estado actual            | Estados permitidos            |
| ------------------------ | ----------------------------- |
| `PENDIENTE_CONFIRMACION` | `EN_PREPARACION`, `CANCELADO` |
| `EN_PREPARACION`         | `LISTO`, `CANCELADO`          |
| `LISTO`                  | `ENTREGADO`, `NO_RECOGIDO`    |
| `ENTREGADO`              | Ninguna                       |
| `NO_RECOGIDO`            | Ninguna                       |
| `CANCELADO`              | Ninguna                       |

Efectos:

* Al pasar a `LISTO`: se fija `limiteRecogida = ahora + LIMITE_RECOGIDA_MINUTOS` (default 30).
* Al pasar a `ENTREGADO`: se fija `entregadoEn`.
* Al pasar a `CANCELADO`: se devuelve stock.

### POST /empleado/pedidos/validar-qr

```json
{ "codigoQr": "PED-..." }
```

Valida el QR y marca el pedido como `ENTREGADO` si está en `EN_PREPARACION` o `LISTO`.

Responde el pedido actualizado.

Errores:

* QR no encontrado: `404`.
* Ya entregado, cancelado o estado inválido: `409`.

## Máquina de estados del pedido

```
PENDIENTE_CONFIRMACION → EN_PREPARACION → LISTO → ENTREGADO
```

Flujo principal:

* `PENDIENTE_CONFIRMACION` → `EN_PREPARACION`: confirmar “Voy por él”.
* `EN_PREPARACION` → `LISTO`: empleado.
* `LISTO` → `ENTREGADO`: QR o empleado.

Salidas alternas:

* `PENDIENTE_CONFIRMACION` → `CANCELADO`: usuario cancela o expira confirmación.
* `EN_PREPARACION` → `CANCELADO`: usuario o empleado cancela.
* `LISTO` → `NO_RECOGIDO`: expira límite de recogida o job.

## Reputación

Se registra incumplimiento cuando un pedido pasa a `NO_RECOGIDO`.

| Incumplimientos en los últimos 30 días | Estado                                        |
| -------------------------------------- | --------------------------------------------- |
| 1.º                                    | `ADVERTIDO`                                   |
| 2.º                                    | `RESTRINGIDO` por 7 días (`restringidoHasta`) |
| 3.º                                    | `SOLO_PRESENCIAL`                             |

Recuperación: si no hay incumplimientos en los últimos 30 días, vuelve a `NORMAL`. Se recalcula al consultar o crear pedido.

Mientras está `RESTRINGIDO` vigente o `SOLO_PRESENCIAL`, no puede crear pedidos anticipados.

## Jobs periódicos

Se ejecutan cada 30 segundos.

{% stepper %}
{% step %}
## Cancelar pendientes sin confirmar

Los pedidos `PENDIENTE_CONFIRMACION` con más de `CONFIRMACION_MINUTOS` —default 5— pasan a `CANCELADO` y devuelven stock.
{% endstep %}

{% step %}
## Marcar no recogidos

Los pedidos `LISTO` cuyo `limiteRecogida` ya venció pasan a `NO_RECOGIDO` y generan incumplimiento/reputación.
{% endstep %}
{% endstepper %}

## Códigos de error comunes

| Código | Descripción                                                                                     |
| ------ | ----------------------------------------------------------------------------------------------- |
| `400`  | Validación / datos inválidos                                                                    |
| `401`  | No autenticado / token inválido                                                                 |
| `403`  | Sin permisos / reputación restringida                                                           |
| `404`  | Recurso no encontrado                                                                           |
| `409`  | Conflicto de estado: transición inválida, confirmación expirada, QR ya usado o correo duplicado |
| `500`  | Error interno                                                                                   |

## Usuarios de prueba

| Rol        | Correo              | Contraseña   |
| ---------- | ------------------- | ------------ |
| Empleado   | empleado@upt.edu.mx | Empleado123! |
| Empleado   | admin@upt.edu.mx    | Empleado123! |
| Estudiante | alumno1@upt.edu.mx  | Alumno123!   |
| Estudiante | alumno2@upt.edu.mx  | Alumno123!   |
| Estudiante | alumno3@upt.edu.mx  | Alumno123!   |
| Estudiante | alumno4@upt.edu.mx  | Alumno123!   |
| Estudiante | alumno5@upt.edu.mx  | Alumno123!   |
