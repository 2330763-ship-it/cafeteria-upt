package comedorapp.sensors

/** En Desktop no hay GPS: "Ya llegué" solo se puede probar en Android. */
private object DesktopLocationProvider : LocationProvider {
    override val soportado: Boolean = false
    override fun permisoConcedido(): Boolean = false
    override fun ubicacionHabilitada(): Boolean = false
    override fun solicitarPermiso(onResult: (Boolean) -> Unit) = onResult(false)
    override fun abrirAjustes() = Unit
    override fun abrirAjustesUbicacion() = Unit
    override suspend fun obtenerUbicacionActual(): UbicacionResultado =
        UbicacionResultado.Error("La ubicación solo está disponible en la app Android.")
}

actual fun createLocationProvider(): LocationProvider = DesktopLocationProvider
