package comedorapp.data.preferences

/** Cifra/descifra valores sensibles (token) por plataforma. */
expect object TokenCipher {
    fun encrypt(value: String): String
    fun decrypt(value: String): String?
}
