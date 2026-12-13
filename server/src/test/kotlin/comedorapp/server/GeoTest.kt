package comedorapp.server

import comedorapp.shared.Geo
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeoTest {

    private fun assertCerca(esperado: Double, actual: Double, tolerancia: Double = 1.0) {
        assertTrue(
            abs(esperado - actual) <= tolerancia,
            "Se esperaba ~$esperado m, se obtuvo $actual m",
        )
    }

    @Test
    fun `la misma coordenada da distancia cero`() {
        assertEquals(0.0, Geo.distanciaMetros(20.0833, -98.3667, 20.0833, -98.3667), 0.0001)
    }

    @Test
    fun `un grado de longitud en el ecuador son 111194 metros`() {
        // 2 * PI * R / 360 con R = 6371000 m.
        assertCerca(111194.93, Geo.distanciaMetros(0.0, 0.0, 0.0, 1.0))
    }

    @Test
    fun `un grado de latitud son 111194 metros`() {
        assertCerca(111194.93, Geo.distanciaMetros(20.0, -98.0, 21.0, -98.0))
    }

    @Test
    fun `cien metros al norte de la cafeteria`() {
        val deltaLat = 100.0 / 111194.93
        assertCerca(100.0, Geo.distanciaMetros(20.0833, -98.3667, 20.0833 + deltaLat, -98.3667))
    }

    @Test
    fun `la distancia es simetrica`() {
        val ida = Geo.distanciaMetros(19.4326, -99.1332, 20.0833, -98.3667)
        val vuelta = Geo.distanciaMetros(20.0833, -98.3667, 19.4326, -99.1332)
        assertEquals(ida, vuelta, 0.0001)
    }
}
