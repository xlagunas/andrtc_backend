package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.user.UserDto
import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.stereotype.Component
import java.io.Serializable
import java.time.Instant
import java.util.Base64
import java.util.Calendar
import java.util.Date

@Component
class JwtTokenUtil : Serializable {

    @Value("\${jwt.secret}")
    private lateinit var secret: String

    @Value("\${jwt.expiration}")
    private var expiration: Long = 0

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

    fun getUsernameFromToken(token: String?): String? =
        try {
            getClaimsFromToken(token)?.subject
        } catch (e: Exception) {
            null
        }

    fun getCreatedInstantFromToken(token: String?): Instant? =
        try {
            (getClaimsFromToken(token)?.get(CLAIM_KEY_CREATED) as? Number)
                ?.let { Instant.ofEpochMilli(it.toLong()) }
        } catch (e: Exception) {
            null
        }

    fun getExpirationInstantFromToken(token: String?): Instant? =
        try {
            getClaimsFromToken(token)?.expiration?.toInstant()
        } catch (e: Exception) {
            null
        }

    fun getAudienceFromToken(token: String?): String? =
        try {
            getClaimsFromToken(token)?.get(CLAIM_KEY_AUDIENCE) as? String
        } catch (e: Exception) {
            null
        }

    private fun getClaimsFromToken(token: String?): Claims? =
        try {
            Jwts.parser()
                .setSigningKey(secret)
                .parseClaimsJws(token)
                .body
        } catch (e: Exception) {
            null
        }

    private fun isTokenExpired(token: String?): Boolean {
        val expiration = getExpirationInstantFromToken(token) ?: return true
        return expiration.isBefore(Calendar.getInstance().toInstant())
    }

    fun generateToken(userDetails: UserDetails): String {
        val claims = HashMap<String, Any>()
        claims[CLAIM_KEY_USERNAME] = userDetails.username
        claims[CLAIM_KEY_CREATED] = Instant.now().toEpochMilli()
        return doGenerateToken(claims)
    }

    private fun doGenerateToken(claims: Map<String, Any>): String {
        val createdInstant = Instant.ofEpochMilli((claims[CLAIM_KEY_CREATED] as Number).toLong())
        val expirationInstant = createdInstant.plusMillis(expiration * 1000)

        println("doGenerateToken $createdInstant")

        return Jwts.builder()
            .setClaims(claims)
            .setExpiration(Date.from(expirationInstant))
            .signWith(SignatureAlgorithm.HS512, secret)
            .compact()
    }

    fun refreshToken(token: String?): String? =
        try {
            val claims = getClaimsFromToken(token)!!
            claims[CLAIM_KEY_CREATED] = Instant.now().toEpochMilli()
            doGenerateToken(claims)
        } catch (e: Exception) {
            null
        }

    fun validateToken(token: String?, userDetails: UserDetails): Boolean {
        val user = userDetails as UserDto
        val username = getUsernameFromToken(token)
        val created = getCreatedInstantFromToken(token)

        return username == user.username &&
            !isTokenExpired(token) &&
            !isCreatedBeforeLastPasswordReset(created, user.passwordUpdate)
    }

    private fun isCreatedBeforeLastPasswordReset(created: Instant?, lastPasswordReset: Instant?): Boolean =
        lastPasswordReset != null && created != null && created.isBefore(lastPasswordReset)

    companion object {
        internal const val CLAIM_KEY_USERNAME = "sub"
        internal const val CLAIM_KEY_AUDIENCE = "audience"
        internal const val CLAIM_KEY_CREATED = "created"
        private const val MIN_SECRET_BYTES = 64 // HS512 key size
        private const val serialVersionUID = -3301605591108950415L
    }
}
