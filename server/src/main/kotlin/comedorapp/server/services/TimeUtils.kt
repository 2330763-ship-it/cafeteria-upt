package comedorapp.server.services

import comedorapp.server.auth.ApiException
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/*
 * El proyecto guarda y calcula los tiempos de negocio en UTC, nunca en la zona
 * horaria del servidor. MySQL se configura con serverTimezone=UTC y las columnas
 * `datetime` contienen la hora UTC "de pared" (LocalDateTime).
 */

/** Ahora en UTC como LocalDateTime (lo que se guarda en las columnas `datetime`). */
fun ahoraUtc(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.UTC)

/** Interpreta un LocalDateTime almacenado como UTC. */
fun LocalDateTime.toInstantUtc(): Instant = this.toInstant(TimeZone.UTC)

/** Convierte un Instant a LocalDateTime UTC para persistirlo. */
fun Instant.toLocalDateTimeUtc(): LocalDateTime = this.toLocalDateTime(TimeZone.UTC)

/**
 * Serializa una columna `datetime` (UTC) como ISO-8601 con offset explícito `Z`.
 * Ejemplo: `2026-05-13T14:30:00Z`. Así el cliente no depende de la zona del servidor.
 */
fun LocalDateTime.toUtcIsoString(): String = toInstantUtc().toString()

/**
 * Acepta ISO-8601 con offset (`2026-05-13T14:30:00Z`, `...+06:00`) o sin offset
 * (se interpreta como UTC por compatibilidad). Devuelve siempre un LocalDateTime UTC.
 */
fun parseDateTime(value: String): LocalDateTime =
    runCatching { Instant.parse(value).toLocalDateTime(TimeZone.UTC) }
        .recoverCatching { LocalDateTime.parse(value) }
        .getOrElse {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "Fecha inválida: $value (usa ISO-8601, ej. 2026-05-13T14:30:00Z)",
                "INVALID_DATE",
            )
        }
