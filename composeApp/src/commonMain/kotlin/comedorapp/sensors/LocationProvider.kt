package comedorapp.sensors

/** Coordenadas del dispositivo. */
data class Ubicacion(
    val latitud: Double,
    val longitud: Double,
)

/** Resultado de una lectura puntual de ubicación. */
sealed interface UbicacionResultado {
    data class Ok(val ubicacion: Ubicacion) : UbicacionResultado
    data class Error(val mensaje: String) : UbicacionResultado
}

/**
 * Contrato de plataforma para obtener la ubicación actual.
 *
 * Solo se hace una lectura puntual al pulsar "Ya llegué"; nunca se rastrea
 * la ubicación de forma continua. En Desktop [soportado] es `false`.
 */
interface LocationProvider {
    val soportado: Boolean

    fun permisoConcedido(): Boolean

    /** `true` si el GPS/red de ubicación del dispositivo está encendido. */
    fun ubicacionHabilitada(): Boolean

    fun solicitarPermiso(onResult: (Boolean) -> Unit)

    /** Ajustes de la app (permiso bloqueado). */
    fun abrirAjustes()

    /** Ajustes del sistema para encender la ubicación. */
    fun abrirAjustesUbicacion()

    /** Lectura puntual de la ubicación actual. */
    suspend fun obtenerUbicacionActual(): UbicacionResultado
}

expect fun createLocationProvider(): LocationProvider
