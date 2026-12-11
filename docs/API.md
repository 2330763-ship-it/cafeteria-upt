# API - ComedorApp

Base URL (local): `http://localhost:8080`
Base URL (producción): configurar con URL de Railway.

## Convenciones
- JSON en requests/responses (`Content-Type: application/json`).
- Autenticación: `Authorization: Bearer <JWT>` en endpoints protegidos.
- Errores: `{ "error": "mensaje", "codigo": "CODIGO_OPCIONAL" }`.

## Endpoints (planificados)

### Salud
- `GET /` -> estado básico
- `GET /health` -> healthcheck

### Auth (Fase 2)
- `POST /auth/registro`
- `POST /auth/login`
- `GET /me`
- `POST /dispositivos`

### Menú (Fase 2)
- `GET /categorias`
- `GET /productos?categoria=`
- `GET /promociones`

### Pedidos estudiante (Fase 2/4)
- `POST /pedidos`
- `GET /pedidos`
- `GET /pedidos/{id}`
- `POST /pedidos/{id}/confirmar`
- `POST /pedidos/{id}/cancelar`
- `POST /pedidos/{id}/llegue`

### Empleado (Fase 2/6)
- `GET /empleado/pedidos?estado=`
- `PATCH /empleado/pedidos/{id}/estado`
- `POST /empleado/pedidos/validar-qr`
- CRUD productos/promociones, PATCH disponibilidad/stock

### Interacción (Fase 7)
- `POST/GET /productos/{id}/resenas`
- `GET/POST /pedidos/{id}/mensajes`

### Asistente IA (Fase 7)
- `POST /asistente/chat`

> Detalle de payloads y códigos HTTP se completará al implementar cada fase.
