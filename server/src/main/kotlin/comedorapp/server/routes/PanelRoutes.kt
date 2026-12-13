package comedorapp.server.routes

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.http.content.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

/**
 * Panel web de la cafetería.
 *
 * Los archivos viven en `server/src/main/resources/static/panel`, por lo que se
 * empaquetan en el jar igual que cualquier otro recurso. `/` sigue devolviendo el
 * JSON de la API; el panel se sirve bajo `/panel`.
 */
private const val PANEL_CSP =
    "default-src 'self'; " +
        "script-src 'self'; " +
        // Los estilos en línea se usan solo para anchos de barras/gráficas calculados.
        "style-src 'self' 'unsafe-inline'; " +
        "img-src 'self' data:; " +
        "connect-src 'self'; " +
        "font-src 'self'; " +
        "object-src 'none'; " +
        "base-uri 'none'; " +
        "frame-ancestors 'none'; " +
        "form-action 'self'"

fun Application.configurePanel() {
    // Cabeceras de seguridad solo para el panel (la API queda igual).
    install(createApplicationPlugin("PanelSecurityHeaders") {
        onCall { call ->
            if (call.request.path().startsWith("/panel")) {
                call.response.headers.append("Content-Security-Policy", PANEL_CSP)
                call.response.headers.append("X-Content-Type-Options", "nosniff")
                call.response.headers.append("X-Frame-Options", "DENY")
                call.response.headers.append("Referrer-Policy", "no-referrer")
                // La cámara se usa (opcionalmente) para leer el QR del pedido.
                call.response.headers.append("Permissions-Policy", "camera=(self)")
            }
        }
    })

    routing {
        staticResources("/panel", "static/panel", index = "index.html")
        // `staticResources` sirve el índice en "/panel/"; esta ruta cubre "/panel".
        get("/panel") {
            val html = Thread.currentThread().contextClassLoader
                ?.getResource("static/panel/index.html")
                ?.readText()
            if (html == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "Panel no encontrado"))
            } else {
                call.respondText(html, ContentType.Text.Html.withCharset(Charsets.UTF_8))
            }
        }
    }
}
