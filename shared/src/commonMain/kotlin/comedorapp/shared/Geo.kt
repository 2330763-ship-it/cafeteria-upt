package comedorapp.shared

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Utilidades geográficas compartidas por el servidor y la app.
 *
 * La distancia se calcula con la fórmula de Haversine sobre una Tierra esférica.
 * El servidor SIEMPRE vuelve a calcularla: la app solo la muestra de forma
 * aproximada antes de enviar la llegada.
 */
object Geo {

    /** Radio medio de la Tierra en metros. */
    const val RADIO_TIERRA_METROS = 6371000.0

    /** Distancia en metros entre dos coordenadas (latitud/longitud en grados). */
    fun distanciaMetros(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = (lat2 - lat1).toRadianes()
        val dLng = (lng2 - lng1).toRadianes()
        val a = sin(dLat / 2).let { it * it } +
            cos(lat1.toRadianes()) * cos(lat2.toRadianes()) * sin(dLng / 2).let { it * it }
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return RADIO_TIERRA_METROS * c
    }

    private fun Double.toRadianes(): Double = this * kotlin.math.PI / 180.0
}
