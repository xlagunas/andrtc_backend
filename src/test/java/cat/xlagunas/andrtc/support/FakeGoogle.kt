package cat.xlagunas.andrtc.support

import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.time.Instant
import java.util.Date

/** Stands in for Google: signs ID tokens with its own key and serves the public half as a JWK set. */
class FakeGoogle : AutoCloseable {

    val key: RSAKey = RSAKeyGenerator(2048).keyID(KEY_ID).generate()

    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(JWKSet(key.toPublicJWK()).toString())
                    .build()
        }
        start()
    }

    val jwkSetUri: String = server.url("/certs").toString()

    fun token(
        nonce: String,
        subject: String = "sub-1",
        key: RSAKey = this.key,
        type: String? = null,
        claims: JWTClaimsSet.Builder.() -> Unit = {}
    ): String {
        val header = JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.keyID)
            .type(type?.let { JOSEObjectType(it) })
            .build()
        return SignedJWT(header, claimsSet(nonce, subject, claims)).apply { sign(RSASSASigner(key)) }.serialize()
    }

    fun claimsSet(
        nonce: String,
        subject: String = "sub-1",
        claims: JWTClaimsSet.Builder.() -> Unit = {}
    ): JWTClaimsSet =
        JWTClaimsSet.Builder()
            .issuer("https://accounts.google.com")
            .audience(CLIENT_ID)
            .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
            .subject(subject)
            .claim("nonce", nonce)
            .claim("email", "$subject@example.com")
            .claim("email_verified", true)
            .claim("given_name", "Anna")
            .claim("family_name", "Puig")
            .apply(claims)
            .build()

    override fun close() = server.close()

    companion object {
        const val CLIENT_ID = "test-client-id"
        const val KEY_ID = "test-key"
    }
}
