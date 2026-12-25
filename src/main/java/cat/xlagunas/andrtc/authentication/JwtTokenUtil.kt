package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.user.UserDto
import com.nimbusds.jose.jwk.source.ImmutableSecret
import com.nimbusds.jose.proc.SecurityContext
import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimNames
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.JwtTypeValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Component
import java.io.Serializable
import java.time.Duration
import java.time.Instant
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@Component
class JwtTokenUtil : Serializable {

    @Value("\${jwt.secret}")
    private lateinit var secret: String

    @Value("\${jwt.expiration}")
    private var expiration: Long = 0

    private val key: SecretKey by lazy { SecretKeySpec(Base64.getDecoder().decode(secret), "HmacSHA512") }

    // The header must be only {"alg":"HS512"}, as jjwt wrote it: no kid and no typ.
    private val encoder by lazy { NimbusJwtEncoder(ImmutableSecret<SecurityContext>(key)) }

    private val decoder by lazy {
        NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build().apply {
            setJwtValidator(
                DelegatingOAuth2TokenValidator(
                    // Setting validators drops Spring's own check of the typ header: it must be JWT or absent.
                    JwtTypeValidator.jwt(),
                    // Spring allows 60 s by default.
                    JwtTimestampValidator(Duration.ZERO).apply { setAllowEmptyExpiryClaim(false) }
                )
            )
        }
    }

    // Stops the startup instead of signing with a guessable key. Never put the value in the message.
    @PostConstruct
    fun checkSecret() {
        val keyBytes = try {
            Base64.getDecoder().decode(secret).size
        } catch (e: IllegalArgumentException) {
            0
        }
        check(keyBytes >= MIN_SECRET_BYTES) {
            "JWT_SECRET must be base64 of at least $MIN_SECRET_BYTES random bytes (openssl rand -base64 64)"
        }
    }

    fun getUsernameFromToken(token: String?): String? = decode(token)?.subject

    fun getCreatedInstantFromToken(token: String?): Instant? = decode(token)?.created()

    fun getExpirationInstantFromToken(token: String?): Instant? = decode(token)?.expiresAt

    // Null unless we signed it with HS512 and it has not expired.
    private fun decode(token: String?): Jwt? =
        try {
            token?.let { decoder.decode(it) }
        } catch (e: Exception) {
            null
        }

    private fun Jwt.created(): Instant? =
        (claims[CLAIM_KEY_CREATED] as? Number)?.let { Instant.ofEpochMilli(it.toLong()) }

    fun generateToken(userDetails: UserDetails): String =
        doGenerateToken(mapOf(JwtClaimNames.SUB to userDetails.username))

    // Sets created and exp, replacing the ones the claims may already have.
    private fun doGenerateToken(claims: Map<String, Any>): String {
        val now = Instant.now()
        val claimsSet = JwtClaimsSet.builder()
            .claims { it.putAll(claims) }
            .claim(CLAIM_KEY_CREATED, now.toEpochMilli())
            .expiresAt(now.plusSeconds(expiration))
            .build()
        val header = JwsHeader.with(MacAlgorithm.HS512).build()

        return encoder.encode(JwtEncoderParameters.from(header, claimsSet)).tokenValue
    }

    fun refreshToken(token: String?): String? =
        try {
            // Spring invents an iat when the token has none.
            decode(token)?.let { doGenerateToken(it.claims - JwtClaimNames.IAT) }
        } catch (e: Exception) {
            null
        }

    fun validateToken(token: String?, userDetails: UserDetails): Boolean {
        val user = userDetails as UserDto
        // Decoded only once: if it expired between two decodes, created would be null and pass the reset check.
        val jwt = decode(token) ?: return false
        val username = jwt.subject ?: return false

        return username == user.username &&
            !isCreatedBeforeLastPasswordReset(jwt.created(), user.passwordUpdate)
    }

    private fun isCreatedBeforeLastPasswordReset(created: Instant?, lastPasswordReset: Instant?): Boolean =
        lastPasswordReset != null && created != null && created.isBefore(lastPasswordReset)

    companion object {
        internal const val CLAIM_KEY_CREATED = "created"
        private const val MIN_SECRET_BYTES = 64 // HS512 key size
        private const val serialVersionUID = -3301605591108950415L
    }
}
