package comedorapp.data.preferences

/** En Desktop/JVM no se usa Keystore; el cifrado aplica en Android. */
actual object TokenCipher {
    actual fun encrypt(value: String): String = value
    actual fun decrypt(value: String): String? = value
}
