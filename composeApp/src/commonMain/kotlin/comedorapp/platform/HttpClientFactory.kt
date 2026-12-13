package comedorapp.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Configuración común del cliente HTTP usada por todas las plataformas. */
fun buildHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    // Manejamos los códigos de error manualmente para mostrar mensajes claros.
    expectSuccess = false
    install(HttpTimeout) {
        // Suficiente para redes móviles lentas sin dejar la UI esperando indefinidamente.
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 20_000
    }
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
        })
    }
    defaultRequest {
        contentType(ContentType.Application.Json)
    }
}

/** Crea el cliente HTTP con el motor propio de cada plataforma. */
expect fun createPlatformHttpClient(): HttpClient
