package cat.xlagunas.andrtc.social

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Single-use nonces that tie an ID token to a sign-in started here. A nonce carries its own expiry and
 * signature, so only the spent ones are remembered. They live in memory: this assumes a single server.
 */
class NonceService(jwtSecret: String, private val clock: Clock = Clock.systemUTC()) {

    // Derived with its own label, so that a nonce can never pass as a session token or the other way round.
    private val key = SecretKeySpec(
        hmac(SecretKeySpec(Base64.getDecoder().decode(jwtSecret), ALGORITHM), KEY_LABEL.toByteArray()),
        ALGORITHM
    )
    private val random = SecureRandom()
    private val spent = ConcurrentHashMap<String, Long>()

    internal val spentCount: Int get() = spent.size

    fun issue(): String {
        val payload = ByteBuffer.allocate(PAYLOAD_BYTES)
            .put(ByteArray(RANDOM_BYTES).also(random::nextBytes))
            .putLong(now() + LIFETIME.seconds)
            .array()
        return encode(payload + hmac(key, payload))
    }

    /** Ours, not expired and not spent. It does not spend it. */
    fun isUsable(nonce: String): Boolean = expiryIfCurrent(nonce, now()) != null && !spent.containsKey(nonce)

    /** Spends the nonce: true for exactly one caller. */
    fun consume(nonce: String): Boolean {
        val now = now()
        val expiry = expiryIfCurrent(nonce, now) ?: return false
        spent.values.removeIf { it <= now }
        return spent.putIfAbsent(nonce, expiry) == null
    }

    private fun expiryIfCurrent(nonce: String, now: Long): Long? {
        val bytes = try {
            Base64.getUrlDecoder().decode(nonce)
        } catch (e: IllegalArgumentException) {
            return null
        }
        // Only the exact text that was issued: another spelling of the same bytes could be spent again.
        if (bytes.size != PAYLOAD_BYTES + SIGNATURE_BYTES || encode(bytes) != nonce) return null
        val payload = bytes.copyOfRange(0, PAYLOAD_BYTES)
        if (!MessageDigest.isEqual(hmac(key, payload), bytes.copyOfRange(PAYLOAD_BYTES, bytes.size))) return null
        return ByteBuffer.wrap(payload).getLong(RANDOM_BYTES).takeIf { it > now }
    }

    private fun now() = clock.instant().epochSecond

    private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun hmac(key: SecretKeySpec, data: ByteArray): ByteArray =
        Mac.getInstance(ALGORITHM).apply { init(key) }.doFinal(data)

    private companion object {
        const val ALGORITHM = "HmacSHA256"
        const val KEY_LABEL = "viv-social-nonce-v1"
        const val RANDOM_BYTES = 16
        const val PAYLOAD_BYTES = RANDOM_BYTES + Long.SIZE_BYTES
        const val SIGNATURE_BYTES = 32
        val LIFETIME: Duration = Duration.ofMinutes(30)
    }
}
