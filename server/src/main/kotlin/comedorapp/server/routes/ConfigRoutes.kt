package comedorapp.server.routes

import comedorapp.server.config.AppConfig
import comedorapp.shared.ConfigCafeteriaDto
import io.ktor.server.response.*
import io.ktor.server.routing.*

/** Configuración pública para mostrar la distancia antes de enviar "Ya llegué". */
fun Route.configRoutes(config: AppConfig) {
    get("/config/cafeteria") {
        call.respond(
            ConfigCafeteriaDto(
                latitud = config.cafeteriaLat,
                longitud = config.cafeteriaLng,
                radioMetros = config.cafeteriaRadiusMeters,
            ),
        )
    }
}
