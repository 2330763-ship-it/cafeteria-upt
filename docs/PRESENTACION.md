# Esquema de presentación - ComedorApp (10–12 diapositivas)

> Duración objetivo: 10 minutos de exposición + demo integrada (ver `docs/DEMO.md`).
> Rúbrica: presentación 10% · proyecto en servidor remoto 20% · interacción entre
> usuarios 30% · funcionalidad 40% (APIs 10%, push 15%, sensores 15%).

| # | Diapositiva | Tiempo | Rúbrica |
|---|---|---|---|
| 1 | Portada y problema | 0:30 | Presentación |
| 2 | Solución y alcance | 0:40 | Presentación |
| 3 | Arquitectura del sistema | 1:00 | Servidor remoto / APIs |
| 4 | Modelo de datos | 0:50 | APIs / servidor |
| 5 | Servidor en Railway y panel web | 1:00 | Servidor remoto 20% |
| 6 | Flujo del estudiante (pedido y QR) | 1:00 | APIs 10% |
| 7 | Interacción estudiante ↔ cafetería | 1:20 | Interacción 30% |
| 8 | Notificaciones push | 0:50 | Push 15% |
| 9 | Sensores: GPS y cámara QR | 0:50 | Sensores 15% |
| 10 | Reseñas y asistente de IA | 0:50 | Funcionalidad / APIs |
| 11 | UI/UX móvil y web | 0:50 | Interacción / presentación |
| 12 | Cierre, pruebas y aprendizaje | 0:40 | Presentación 10% |

## Diapositiva 1 — Portada y problema
**Contenido:** nombre del proyecto, integrantes, materia/fecha. Tres bullets: filas,
menú desconocido y pago en efectivo; pedidos no recogidos y desperdicio.
**Mostrar:** logo cálido de ComedorApp. **Decir:** el problema en una frase.

## Diapositiva 2 — Solución y alcance
**Contenido:**
- Estudiante: menú, carrito, pedido, QR, chat, reseñas, asistente.
- Cafetería: app de empleado y panel web (pedidos, menú, promociones, resumen).
- Pago **solo en efectivo al recoger**; reglas de confirmación (5 min) y recogida (30 min).
**Mostrar:** captura del menú y del panel. **No** prometer pagos en línea.

## Diapositiva 3 — Arquitectura del sistema
**Contenido:** monorepo KMP, Ktor, MySQL, FCM, Gemini y panel servido por el mismo jar.
**Mostrar** este diagrama Mermaid:

```mermaid
flowchart LR
    subgraph Clientes
        A[App Android estudiante<br/>Compose Multiplatform]
        B[App Android modo empleado]
        W[Panel web /panel<br/>HTML + CSS + JS]
    end
    subgraph Servidor["Ktor (Railway)"]
        R[API REST + JWT]
        P[Panel estático + CSP]
        S[Servicios: pedidos, chat, reseñas, asistente]
    end
    DB[(MySQL)]
    FCM[Firebase Cloud Messaging]
    IA[Gemini API]

    A -->|HTTPS / JSON| R
    B -->|HTTPS / JSON| R
    W -->|HTTPS / JSON| R
    R --> S
    S --> DB
    R --> P
    S -->|HTTP v1 OAuth2| FCM
    FCM -->|push| A
    FCM -->|push| B
    S -->|REST generateContent| IA
```

**Decir:** un solo despliegue, misma API y mismo JWT para móvil y web.

## Diapositiva 4 — Modelo de datos
**Contenido:** tablas principales y relaciones; precios históricos por pedido.
**Mostrar** este diagrama Mermaid:

```mermaid
erDiagram
    USUARIOS ||--o{ PEDIDOS : realiza
    USUARIOS ||--o{ RESENAS : escribe
    USUARIOS ||--o{ MENSAJES_PEDIDO : envia
    USUARIOS ||--o{ DISPOSITIVOS : registra
    CATEGORIAS ||--o{ PRODUCTOS : agrupa
    PRODUCTOS ||--o{ PEDIDO_PRODUCTOS : incluye
    PEDIDOS ||--o{ PEDIDO_PRODUCTOS : contiene
    PEDIDOS ||--o{ MENSAJES_PEDIDO : tiene
    PEDIDOS ||--o| LLEGADAS : registra
    PEDIDOS ||--o{ NOTIFICACIONES_ENVIADAS : deduplica
    PRODUCTOS ||--o{ RESENAS : recibe
    PEDIDOS ||--o{ INCUMPLIMIENTOS : genera

    USUARIOS {
        int id PK
        string nombre
        string correo
        string password_hash
        string rol
        string reputacion_estado
    }
    PEDIDOS {
        int id PK
        int usuario_id FK
        string estado
        decimal total
        string codigo_qr
        datetime creado_en
        datetime confirmado_en
        datetime limite_recogida
        datetime entregado_en
    }
    PEDIDO_PRODUCTOS {
        int pedido_id FK
        int producto_id FK
        int cantidad
        decimal precio
    }
    MENSAJES_PEDIDO {
        int id PK
        int pedido_id FK
        int emisor_id FK
        text texto
        datetime fecha
    }
    RESENAS {
        int id PK
        int producto_id FK
        int usuario_id FK
        int calificacion
        string comentario
    }
```

**Decir:** `pedido_productos` guarda el precio histórico; el total no se recalcula si
cambia el menú. `mensajes_leidos` permite el contador sin modificar mensajes.

## Diapositiva 5 — Servidor remoto y panel web
**Contenido:** Railway + MySQL, `GET /health`, `/panel`; JWT con roles; CSP y cabeceras;
sesión en `sessionStorage`; sin `innerHTML` para datos de usuarios.
**Mostrar:** navegador con `/health`, `/panel` y el tablero; DevTools → Network (HTTPS).
**Decir:** el panel rechaza estudiantes en cliente y servidor; un `401` cierra sesión.

## Diapositiva 6 — Flujo del estudiante y APIs
**Contenido:** login → menú → carrito → `POST /pedidos` → QR → confirmar → push → listo.
**Mostrar:** captura del pedido con QR y cuenta regresiva.
**Decir:** validaciones en servidor: stock, disponibilidad, reputación, transición de
estados; Room como caché offline.

## Diapositiva 7 — Interacción estudiante ↔ cafetería (30%)
**Contenido:** panel en vivo: pedido nuevo por polling 5 s, marcar listo, chat por pedido
(polling 4 s, insignias, solo lectura al cerrar), reseñas tras entrega.
**Mostrar:** demo en vivo o capturas lado a lado (app + panel).
**Decir:** permisos de chat (dueño/empleado), una reseña por usuario/producto y upsert.

## Diapositiva 8 — Notificaciones push (15%)
**Contenido:** FCM HTTP v1 con OAuth2 firmado; eventos `PEDIDO_CREADO`,
`PEDIDO_CONFIRMADO`, `PEDIDO_LISTO`, recordatorio, no recogido, cancelado y chat;
deduplicación en `notificaciones_enviadas`; envío en segundo plano.
**Mostrar:** notificación real y captura de `Cuenta → Notificaciones`.
**Decir:** si FCM falla, la operación del pedido no se rompe.

## Diapositiva 9 — Sensores (15%)
**Contenido:** GPS puntual con FusedLocationProvider; validación Haversine en servidor;
radio configurable; cámara CameraX + ML Kit para QR; permisos explicados y ajustes.
**Mostrar:** “Ya llegué” dentro del radio y validación del QR en el panel.
**Decir:** el cliente nunca decide si la ubicación es válida.

## Diapositiva 10 — Reseñas y asistente de IA
**Contenido:** promedio/total con consultas; solo tras pedido entregado; asistente con
prompt del servidor, menú real, Gemini, validación de ids, rate limit y anti-inyección.
**Mostrar:** calificación y respuesta “Tengo $50 y 10 minutos”.
**Decir:** la llave de Gemini nunca va en la URL ni en logs; sin llave el endpoint da 503.

## Diapositiva 11 — UI/UX móvil y web
**Contenido:** misma identidad cálida y colores de estado; móvil touch-first/offline,
panel desktop-first/online; estados de carga/vacío/error, reintento, tema oscuro,
accesibilidad y foco.
**Mostrar:** móvil y panel lado a lado, tema claro/oscuro y vista angosta.
**Decir:** cada plataforma se diseñó para su contexto, no es la misma pantalla escalada.

## Diapositiva 12 — Cierre
**Contenido:** pruebas automatizadas (H2, FCM/LLM simulados), build demo HTTPS, fases
0–9 completas, aprendizajes y trabajo futuro (panel de reportes, notificaciones web,
pagos cuando el negocio lo permita).
**Mostrar:** comando del APK demo y agradecimiento.

## Notas para exponer
- No leer las diapositivas: usar una idea por bullet y apoyarse en la demo.
- Mantener el orden del guion `docs/DEMO.md`; si algo falla, pasar al plan B sin disculparse.
- Cerrar cada bloque con la frase “esto cumple el criterio X de la rúbrica”.
