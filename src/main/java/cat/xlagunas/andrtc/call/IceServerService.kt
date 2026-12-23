package cat.xlagunas.andrtc.call

import java.time.Clock
import java.time.Duration
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Temporary credentials for our TURN server. coturn shares the secret and works out the same password
 * from the username (its `use-auth-secret` mode), so neither side has to ask the other.
 */
class IceServerService(
    private val host: String,
    private val secret: String,
    private val clock: Clock = Clock.systemUTC()
) {

    /** Empty when no TURN server is configured. */
    fun iceServersFor(userId: Long): List<IceServerDto> {
        if (host.isBlank() || secret.isBlank()) return emptyList()
        // coturn reads the text before the colon as the time the credential expires.
        val username = "${clock.instant().plus(LIFETIME).epochSecond}:$userId"
        return listOf(
            IceServerDto(listOf("stun:$host:$PORT")),
            IceServerDto(
                listOf("turn:$host:$PORT?transport=udp", "turn:$host:$PORT?transport=tcp"),
                username,
                sign(username)
            )
        )
    }

    private fun sign(username: String): String {
        val mac = Mac.getInstance(ALGORITHM).apply { init(SecretKeySpec(secret.toByteArray(), ALGORITHM)) }
        return Base64.getEncoder().encodeToString(mac.doFinal(username.toByteArray()))
    }

    private companion object {
        const val ALGORITHM = "HmacSHA1" // The one coturn uses.
        const val PORT = 3478
        val LIFETIME: Duration = Duration.ofHours(24)
    }
}
