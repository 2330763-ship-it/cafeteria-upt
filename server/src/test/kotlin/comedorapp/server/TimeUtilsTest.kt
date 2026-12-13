package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.services.parseDateTime
import comedorapp.server.services.toInstantUtc
import comedorapp.server.services.toUtcIsoString
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TimeUtilsTest {

    @Test
    fun `serializa LocalDateTime UTC con sufijo Z`() {
        val valor = LocalDateTime.parse("2026-05-13T14:30:00")
        assertEquals("2026-05-13T14:30:00Z", valor.toUtcIsoString())
    }

    @Test
    fun `parseDateTime acepta Z y convierte a UTC`() {
        val utc = parseDateTime("2026-05-13T14:30:00Z")
        assertEquals("2026-05-13T14:30:00Z", utc.toInstantUtc().toString())
    }

    @Test
    fun `parseDateTime acepta offset explicito`() {
        // 08:30 en America/Mexico_City (UTC-6) == 14:30 UTC
        val utc = parseDateTime("2026-05-13T08:30:00-06:00")
        assertEquals("2026-05-13T14:30:00Z", utc.toInstantUtc().toString())
    }

    @Test
    fun `parseDateTime sin offset se interpreta como UTC`() {
        val utc = parseDateTime("2026-05-13T14:30:00")
        assertEquals("2026-05-13T14:30:00Z", utc.toInstantUtc().toString())
    }

    @Test
    fun `parseDateTime invalido responde 400`() {
        val error = assertFailsWith<ApiException> { parseDateTime("no-es-fecha") }
        assertEquals("INVALID_DATE", error.codigo)
    }
}
