package cat.xlagunas.andrtc.social

import org.slf4j.LoggerFactory
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimValidator
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.JwtTypeValidator
import org.springframework.security.oauth2.jwt.JwtValidationException
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.web.client.RestTemplate
import java.time.Duration

/**
 * Accepts the RS256 ID tokens that Google signs for one of [clientIds]. The keys are fetched from [jwkSetUri]
 * and cached. It does not check that the nonce was issued by us: that is up to the caller.
 */
class GoogleIdTokenVerifier(clientIds: List<String>, jwkSetUri: String) : IdTokenVerifier {

    private val decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
        .restOperations(RestTemplate(SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(CONNECT_TIMEOUT)
            setReadTimeout(READ_TIMEOUT)
        }))
        .build()
        .apply {
            setJwtValidator(
                DelegatingOAuth2TokenValidator(
                    // Setting validators drops Spring's own check of the typ header: it must be JWT or absent.
                    JwtTypeValidator.jwt(),
                    // Spring does not check the audience, and by default accepts a token without an expiry.
                    JwtTimestampValidator(CLOCK_SKEW).apply { setAllowEmptyExpiryClaim(false) },
                    JwtClaimValidator<Any>("iss") { it.toString() in ISSUERS },
                    JwtClaimValidator<List<String>>("aud") { audience -> audience.any { it in clientIds } }
                )
            )
        }

    override fun verify(idToken: String): VerifiedIdentity {
        val jwt = decode(idToken)
        val subject = jwt.subject
        val nonce = jwt.getClaimAsString("nonce")
        if (subject == null || !isUsableSubject(subject) || nonce.isNullOrBlank()) {
            log.info("ID token refused: missing or unusable sub or nonce")
            throw SocialException(SocialErrorCode.INVALID_TOKEN)
        }
        val email = jwt.text("email")
        return VerifiedIdentity(
            provider = PROVIDER,
            subject = subject,
            nonce = nonce,
            email = email,
            emailVerified = email != null && jwt.getClaimAsBoolean("email_verified") == true,
            firstName = jwt.text("given_name") ?: jwt.text("name"),
            lastName = jwt.text("family_name"),
            picture = jwt.text("picture")
        )
    }

    // Never log the exception itself or the token: both can carry personal data.
    private fun decode(idToken: String): Jwt =
        try {
            decoder.decode(idToken)
        } catch (e: BadJwtException) {
            val reasons = (e as? JwtValidationException)?.errors?.joinToString { it.description.orEmpty() }.orEmpty()
            log.info("ID token refused: {} {}", e.javaClass.simpleName, reasons)
            throw SocialException(SocialErrorCode.INVALID_TOKEN)
        } catch (e: JwtException) {
            log.info("ID token not checked: {}", e.javaClass.simpleName)
            throw SocialException(SocialErrorCode.PROVIDER_UNAVAILABLE)
        }

    private fun isUsableSubject(subject: String) =
        subject.isNotBlank() && subject.length <= MAX_SUBJECT_LENGTH && subject.all { it.code < 128 }

    private fun Jwt.text(claim: String): String? = getClaimAsString(claim)?.takeIf { it.isNotBlank() }

    companion object {
        const val PROVIDER = "google"
        private val ISSUERS = setOf("https://accounts.google.com", "accounts.google.com")
        private val CLOCK_SKEW = Duration.ofSeconds(60)
        private val CONNECT_TIMEOUT = Duration.ofSeconds(2)
        private val READ_TIMEOUT = Duration.ofSeconds(3)
        private const val MAX_SUBJECT_LENGTH = 255
        private val log = LoggerFactory.getLogger(GoogleIdTokenVerifier::class.java)
    }
}
