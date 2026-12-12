package comedorapp.server.auth

import org.mindrot.jbcrypt.BCrypt

object PasswordService {
    fun hash(password: String): String = BCrypt.hashpw(password, BCrypt.gensalt())

    fun verify(password: String, hash: String): Boolean =
        runCatching { BCrypt.checkpw(password, hash) }.getOrDefault(false)
}
