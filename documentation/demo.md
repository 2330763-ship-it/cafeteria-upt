# Guion de demostración - ComedorApp (8–10 minutos)

> Objetivo: mostrar el sistema completo en el servidor remoto, la interacción entre
> estudiante y cafetería, los sensores y el panel web, siguiendo los criterios de la
> rúbrica: presentación (10%), proyecto en servidor remoto (20%), interacción entre
> usuarios (30%) y funcionalidad (40%: APIs 10%, push 15%, sensores 15%).

Servidor de producción: **https://cafeteria-upt-production.up.railway.app**
Panel web: **https://cafeteria-upt-production.up.railway.app/panel**

## Antes de empezar (checklist de 5 minutos)

- [ ] `GET /health` responde `200` y `{"status":"healthy"}` en el servidor de Railway.
- [ ] `GET /panel` abre el login del panel (HTTPS, sin advertencias de certificado).
- [ ] Variables del servicio backend en Railway: `JWT_SECRET`, MySQL (`MYSQL*`), `FCM_SERVICE_ACCOUNT_JSON`, `LLM_API_KEY`, `LLM_MODEL`, `EMPLEADO_PASSWORD`, `ESTUDIANTE_PASSWORD` (si cambiaron, el servidor ya reinició y actualizó hashes).
- [ ] `APP_ENV=production` y `DB_RESET` **sin definir o en `false`**.
- [ ] Emulador/dispositivo Android **con Google Play** (push y FusedLocation), internet activo y hora automática.
- [ ] Ubicación simulada en `Extended Controls → Location` con `20.0833, -98.3667` (cafetería) y **Set Location**.
- [ ] Cámara lista: webcam o imagen del QR en `Extended Controls → Camera` (o plan B con código manual).
- [ ] Cuentas: estudiante `alumno1@upt.edu.mx` y empleado `empleado@upt.edu.mx` (contraseñas en `ESTUDIANTE_PASSWORD` / `EMPLEADO_PASSWORD`).
- [ ] Panel abierto en una pestaña; app del estudiante en el emulador; app del empleado en otro emulador/dispositivo **o** usar el panel como empleado (recomendado para ahorrar tiempo).
- [ ] Volumen del equipo y del emulador al 70%; modo no molestar desactivado.
- [ ] Capturas de respaldo de: menú, pedido, panel, resumen, chat, reseña y asistente.
- [ ] Batería/cargador y segunda red móvil como respaldo.

## Base limpia antes de la presentación

1. En el panel, revisa **Pedidos**: marca como entregados los pedidos de prueba que ya
   fueron recogidos y cancela los que quedaron pendientes (no borres cuentas).
2. En **Promociones**, elimina las promociones de prueba que no se usarán.
3. En **Menú**, deja los productos base disponibles y sin stock en cero; desactiva los
   productos inventados para pruebas.
4. Cierra sesión en la app del estudiante y borra datos de la app si quieres un arranque
   limpio (Ajustes → Apps → ComedorApp → Almacenamiento → Borrar datos). No es necesario
   tocar la base de datos.
5. **Nunca uses `DB_RESET` en Railway.** El servidor lo rechaza si detecta producción.
6. Verifica que el resumen del día parte de números razonables y que existe al menos un
   pedido nuevo para demostrar el flujo completo.

## Guion (orden exacto)

### 1. Apertura y problema (0:00–0:40) — 10% presentación
**Decir:** “ComedorApp reduce las filas de la cafetería de la UPT: el estudiante pide
desde el celular, paga en efectivo al recoger y el personal administra todo desde el
navegador. El backend corre en Railway y la app es Kotlin Multiplatform.”
**Mostrar:** título de la presentación y, si se puede, `GET /health` en el navegador.

### 2. Servidor remoto y panel (0:40–1:40) — 20% servidor remoto
**Mostrar:** `https://cafeteria-upt-production.up.railway.app/health`, luego `/panel`.
Iniciar sesión como empleado.
**Decir:** “Todo vive en un solo servicio Ktor: API JSON, base MySQL, push FCM, asistente
Gemini y panel web servido desde el mismo jar. El panel es HTML/CSS/JS sin frameworks,
usa el mismo JWT y solo permite rol EMPLEADO.”
**Señalar:** tablero de pedidos, menú, promociones y resumen.

### 3. Menú y pedido del estudiante (1:40–3:10) — 40% funcionalidad (APIs)
**Mostrar en el emulador:** login estudiante → Menú (categorías, precios, tiempo de
preparación con color) → detalle de un producto → carrito → crear pedido.
**Decir:** “La app consume `GET /productos`, `POST /pedidos` y guarda copia local en Room;
el servidor valida stock, disponibilidad y reputación, calcula el total y genera un QR
`PED-…`.”
**Mostrar:** pantalla del pedido con cuenta regresiva de confirmación y QR.

### 4. Interacción en vivo: confirmación, panel y chat (3:10–5:00) — 30% interacción
**Mostrar:** en el emulador, botón **Voy por él**.
**Cambiar al panel:** el pedido aparece en *En preparación* (polling ≤5 s). Abrir 💬 y
enviar “Tu pedido está en preparación”; en el emulador abrir el chat y responder.
**Mostrar:** insignia de no leídos, respuesta del estudiante y que el panel la ve.
**Decir:** “El chat también es por pedido, con permisos de dueño/empleado, límite de
envío y solo lectura al cerrar el pedido.”
**Panel:** **Marcar listo**; vuelve el aviso push al estudiante.

### 5. Push y sensores (5:00–6:40) — 40% funcionalidad (push 15% + sensores 15%)
**Mostrar:** notificación push del pedido listo en el emulador (o `Cuenta → Notificaciones →
Enviar notificación de prueba`).
**Mostrar:** en el estudiante, **Ya llegué** con la ubicación simulada dentro del radio;
el panel marca “Ya llegó”.
**Panel:** validar el QR con el código `PED-…` (campo manual o cámara si el navegador lo
soporta); el pedido pasa a *Entregado*.
**Decir:** “El GPS lo valida el servidor con Haversine, no el cliente; el QR se valida
contra la base y el push se envía en segundo plano sin bloquear la respuesta.”

### 6. Reseñas y asistente (6:40–8:10) — funcionalidad e interacción
**Mostrar:** Historial → **Calificar productos** → estrellas y comentario → guardar.
Abrir el producto y ver el promedio/total actualizado.
**Mostrar:** Menú → **Asistente**, preguntar “Tengo $50 y 10 minutos” y luego “¿Cómo pago?”.
Agregar una sugerencia al carrito.
**Decir:** “El asistente arma el prompt en el servidor con el menú real y reglas de la
cafetería; valida ids contra la BD y trata el texto del usuario como no confiable.”

### 7. Administración y resumen (8:10–9:00) — 20% + 10%
**Panel:** cambiar disponibilidad o precio de un producto; editar la descripción de
“Torta del día”; crear/activar una promoción; mostrar **Resumen** con efectivo,
entregados, no recogidos y promedio confirmación→entrega.
**Decir:** “El panel reutiliza la misma API; un producto con pedidos no se elimina, se
desactiva, y el resumen calcula ‘hoy’ en America/Mexico_City.”

### 8. Cierre y aprendizaje (9:00–9:40)
**Decir:** “El proyecto integra KMP, Ktor, MySQL, FCM, Gemini, sensores y un panel web
seguro en un solo despliegue. Aprendimos a separar capas, validar en el servidor y
diseñar para dos contextos: móvil táctil/offline y web operativa/online.”
**Mostrar:** diagrama de arquitectura de la presentación y agradecer.

## Plan B si algo falla

- **Sin internet o Railway caído:** usar la app en modo offline (menú e historial desde
  Room) y el video/capturas de respaldo; mostrar el panel local con
  `./gradlew :server:run` y debug apuntando a `10.0.2.2:8080`.
- **Push no llega:** mostrar `Cuenta → Notificaciones → Enviar notificación de prueba` y
  las capturas; explicar que FCM requiere Google Play y token registrado.
- **GPS falla:** mostrar el mensaje de error y las capturas de “Llegada registrada”;
  alternativa: entrar al pedido y validar el QR manualmente.
- **Cámara falla:** usar el campo manual del panel o de la app del empleado con el
  código `PED-…` visible en la pantalla del estudiante.
- **Asistente sin cuota:** mostrar una respuesta previa (captura) y explicar el manejo
  de 429/503; el resto de la app sigue funcionando.
- **Proyector/resolución:** usar el panel en 100% de zoom y el emulador en ventana
  separada; tener capturas a 1920×1080.
