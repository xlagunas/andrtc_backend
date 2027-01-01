package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.support.FakeGoogle
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.MACSigner
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.PlainJWT
import com.nimbusds.jwt.SignedJWT
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.ServerSocket
import java.time.Duration
import java.time.Instant
import java.util.Date
import kotlin.system.measureTimeMillis

class GoogleIdTokenVerifierTest {

    private val google = FakeGoogle()
    private val verifier = verifier()

    @AfterEach
    fun tearDown() = google.close()

    @Test
    fun `a valid token gives the identity`() {
        listOf("https://accounts.google.com", "accounts.google.com").forEach { issuer ->
            val identity = verifier.verify(google.token("a-nonce") {
                issuer(issuer)
                claim("picture", "https://lh3.googleusercontent.com/a/x")
            })

            assertThat(identity).isEqualTo(
                VerifiedIdentity(
                    provider = "google", subject = "sub-1", nonce = "a-nonce",
                    email = "sub-1@example.com", emailVerified = true,
                    firstName = "Anna", lastName = "Puig", picture = "https://lh3.googleusercontent.com/a/x"
                )
            )
        }
    }

    @Test
    fun `a token that says it is a JWT is accepted`() {
        assertThat(verifier.verify(google.token("a-nonce", type = "JWT")).subject).isEqualTo("sub-1")
    }

    @Test
    fun `the first name falls back to name`() {
        val identity = verifier.verify(google.token("a-nonce") {
            claim("given_name", null)
            claim("name", "Anna Puig")
        })

        assertThat(identity.firstName).isEqualTo("Anna Puig")
    }

    @Test
    fun `missing optional claims are null`() {
        val identity = verifier.verify(google.token("a-nonce") {
            claim("family_name", null)
            claim("picture", null)
            claim("email", null)
        })

        assertThat(identity.lastName).isNull()
        assertThat(identity.picture).isNull()
        assertThat(identity.email).isNull()
        assertThat(identity.emailVerified).isFalse()
    }

    @Test
    fun `an email that is not verified is reported`() {
        listOf(false, null).forEach { verified ->
            val identity = verifier.verify(google.token("a-nonce") { claim("email_verified", verified) })

            assertThat(identity.emailVerified).describedAs("email_verified $verified").isFalse()
        }
    }

    @Test
    fun `a token that does not meet every rule is invalid`() {
        val otherKey = RSAKeyGenerator(2048).keyID(FakeGoogle.KEY_ID).generate()
        val hmacToken = SignedJWT(
            JWSHeader.Builder(JWSAlgorithm.HS256).keyID(FakeGoogle.KEY_ID).build(),
            google.claimsSet("a-nonce")
        ).apply { sign(MACSigner(ByteArray(32) { 1 })) }.serialize()

        mapOf(
            "another key with the same kid" to google.token("a-nonce", key = otherKey),
            "another iss" to google.token("a-nonce") { issuer("https://accounts.example.com") },
            "another aud" to google.token("a-nonce") { audience("another-client-id") },
            "no aud" to google.token("a-nonce") { claim("aud", null) },
            "expired" to google.token("a-nonce") { expirationTime(Date.from(Instant.now().minusSeconds(120))) },
            "no exp" to google.token("a-nonce") { claim("exp", null) },
            "no sub" to google.token("a-nonce") { claim("sub", null) },
            "blank sub" to google.token("a-nonce", subject = "   "),
            "sub too long" to google.token("a-nonce", subject = "1".repeat(256)),
            "no nonce" to google.token("a-nonce") { claim("nonce", null) },
            "unsigned" to PlainJWT(google.claimsSet("a-nonce")).serialize(),
            "HS256" to hmacToken,
            "another typ" to google.token("a-nonce", type = "logout+jwt"),
            "not a token" to "garbage"
        ).forEach { (case, token) ->
            val error = assertThrows<SocialException>(case) { verifier.verify(token) }

            assertThat(error.code).describedAs(case).isEqualTo(SocialErrorCode.INVALID_TOKEN)
        }
    }

    @Test
    fun `nothing listening for the keys means the provider is unavailable`() {
        val freePort = ServerSocket(0).use { it.localPort }

        assertUnavailable(verifier("http://localhost:$freePort/certs"))
    }

    @Test
    fun `an error from the key URL means the provider is unavailable`() {
        MockWebServer().use { server ->
            repeat(5) { server.enqueue(MockResponse.Builder().code(500).build()) }
            server.start()

            assertUnavailable(verifier(server.url("/certs").toString()))
        }
    }

    @Test
    fun `a key URL that does not answer means the provider is unavailable`() {
        // The connection is accepted by the backlog, and nothing is ever sent back.
        ServerSocket(0).use { silent ->
            val millis = measureTimeMillis { assertUnavailable(verifier("http://localhost:${silent.localPort}/certs")) }

            assertThat(millis).isLessThan(Duration.ofSeconds(6).toMillis())
        }
    }

    @Test
    fun `a cached key still works when Google is down`() {
        verifier.verify(google.token("a-nonce"))
        google.close()

        assertThat(verifier.verify(google.token("another-nonce")).subject).isEqualTo("sub-1")
    }

    private fun verifier(jwkSetUri: String = google.jwkSetUri) =
        GoogleIdTokenVerifier(listOf(FakeGoogle.CLIENT_ID), jwkSetUri)

    private fun assertUnavailable(verifier: IdTokenVerifier) {
        val error = assertThrows<SocialException> { verifier.verify(google.token("a-nonce")) }

        assertThat(error.code).isEqualTo(SocialErrorCode.PROVIDER_UNAVAILABLE)
    }
}
