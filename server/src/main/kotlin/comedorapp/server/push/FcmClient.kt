package comedorapp.server.push

/** Resultado del intento de envío de un mensaje a un token FCM. */
sealed interface ResultadoEnvioFcm {
    data object Enviado : ResultadoEnvioFcm

    /** El token ya no es válido y debe eliminarse de la tabla de dispositivos. */
    data object TokenInvalido : ResultadoEnvioFcm

    data class Error(val mensaje: String) : ResultadoEnvioFcm
}

/**
 * Contrato mínimo de envío push. Se abstrae para poder simular FCM en las pruebas
 * y para que el servidor siga funcionando si Firebase no está configurado.
 */
interface FcmClient {
    /** `false` cuando no hay credenciales válidas; el servidor continúa operando. */
    val disponible: Boolean

    suspend fun enviar(
        token: String,
        titulo: String,
        cuerpo: String,
        datos: Map<String, String>,
    ): ResultadoEnvioFcm
}

/** Cliente inerte usado cuando FCM no está configurado o la credencial es inválida. */
object FcmNoConfigurado : FcmClient {
    override val disponible: Boolean = false

    override suspend fun enviar(
        token: String,
        titulo: String,
        cuerpo: String,
        datos: Map<String, String>,
    ): ResultadoEnvioFcm = ResultadoEnvioFcm.Error("FCM no configurado")
}
