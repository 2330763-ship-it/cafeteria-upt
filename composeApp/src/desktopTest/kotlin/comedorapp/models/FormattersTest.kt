package comedorapp.models

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class FormattersTest {

    @Test
    fun `fechaCorta convierte UTC a la zona del dispositivo`() {
        val mexico = TimeZone.of("America/Mexico_City")
        assertEquals("2026-03-01 04:00", "2026-03-01T10:00:00Z".fechaCorta(mexico))
    }

    @Test
    fun `fechaCorta conserva fechas antiguas sin offset`() {
        assertEquals("2026-03-01 10:00", "2026-03-01T10:00:00".fechaCorta(TimeZone.UTC))
    }
}
