package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.user.UserDto
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.MACSigner
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.PlainJWT
import com.nimbusds.jwt.SignedJWT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.springframework.test.util.ReflectionTestUtils
import java.time.Instant
import java.util.Base64
import java.util.Date

class JwtTokenUtilTest {

    private lateinit var jwtTokenUtil: JwtTokenUtil
    private val user = UserDto(id = 1, username = "john", password = "irrelevant")

    @BeforeEach
    fun setUp() {
        jwtTokenUtil = JwtTokenUtil()
        ReflectionTestUtils.setField(jwtTokenUtil, "secret", SECRET)
        ReflectionTestUtils.setField(jwtTokenUtil, "expiration", 3600L)
    }

    @Test
    fun `generated token contains the username`() {
        val token = jwtTokenUtil.generateToken(user)

        assertEquals("john", jwtTokenUtil.getUsernameFromToken(token))
    }

    @Test
    fun `generated token expires after the configured time`() {
        val token = jwtTokenUtil.generateToken(user)

        val created = jwtTokenUtil.getCreatedInstantFromToken(token)!!
        val expiration = jwtTokenUtil.getExpirationInstantFromToken(token)!!

        // JWT stores expiration with second precision
        assertEquals(created.epochSecond + 3600, expiration.epochSecond)
    }

    @Test
    fun `fresh token is valid for its user`() {
        val token = jwtTokenUtil.generateToken(user)

        assertTrue(jwtTokenUtil.validateToken(token, user))
    }

    @Test
    fun `token is not valid for a different user`() {
        val token = jwtTokenUtil.generateToken(user)

        assertFalse(jwtTokenUtil.validateToken(token, user.copy(username = "mary")))
    }

    @Test
    fun `expired token is rejected`() {
        ReflectionTestUtils.setField(jwtTokenUtil, "expiration", -10L)
        val token = jwtTokenUtil.generateToken(user)

        assertFalse(jwtTokenUtil.validateToken(token, user))
    }

    @Test
    fun `token created before the last password change is rejected`() {
        val token = jwtTokenUtil.generateToken(user)
        val userWithNewerPassword = user.copy(passwordUpdate = Instant.now().plusSeconds(60))

        assertFalse(jwtTokenUtil.validateToken(token, userWithNewerPassword))
    }

    @Test
    fun `token created after the last password change is accepted`() {
        val token = jwtTokenUtil.generateToken(user)
        val userWithOlderPassword = user.copy(passwordUpdate = Instant.now().minusSeconds(60))

        assertTrue(jwtTokenUtil.validateToken(token, userWithOlderPassword))
    }

    /** Users keep their session through the move from jjwt: this token was made by jjwt 0.9.1 with [SECRET]. */
    @Test
    fun `a token issued by jjwt is still valid`() {
        assertEquals("john", jwtTokenUtil.getUsernameFromToken(JJWT_TOKEN))
        assertEquals(Instant.ofEpochMilli(1766620800123), jwtTokenUtil.getCreatedInstantFromToken(JJWT_TOKEN))
        assertEquals(Instant.ofEpochSecond(4102444800), jwtTokenUtil.getExpirationInstantFromToken(JJWT_TOKEN))
        assertTrue(jwtTokenUtil.validateToken(JJWT_TOKEN, user))
        assertTrue(jwtTokenUtil.validateToken(jwtTokenUtil.refreshToken(JJWT_TOKEN), user))
    }

    /** The exact format jjwt wrote, so that going back to it does not log anybody out. */
    @Test
    fun `generated and refreshed tokens keep the format`() {
        val token = jwtTokenUtil.generateToken(user)

        listOf(token, jwtTokenUtil.refreshToken(token)!!).forEach {
            val jwt = SignedJWT.parse(it)
            val payload = jwt.payload.toJSONObject()

            assertEquals(mapOf("alg" to "HS512"), jwt.header.toJSONObject())
            assertEquals(setOf("sub", "created", "exp"), payload.keys)
            assertEquals("john", payload["sub"])
            assertEquals((payload["created"] as Number).toLong() / 1000 + 3600, (payload["exp"] as Number).toLong())
        }
    }

    @Test
    fun `refresh carries over the claims it does not know`() {
        val refreshed = jwtTokenUtil.refreshToken(signed { claim("audience", "web") })

        assertEquals("web", SignedJWT.parse(refreshed).jwtClaimsSet.getStringClaim("audience"))
    }

    @Test
    fun `tokens not signed by us with HS512 are rejected`() {
        val valid = signed()
        val (header, payload, signature) = valid.split(".")
        val unsigned = PlainJWT(claims()).serialize()
        val otherPayload = signed { subject("mary") }.split(".")[1]

        assertRejected("another key", signed(key = ByteArray(64)))
        assertRejected("alg none", unsigned)
        assertRejected("alg none with a signature", unsigned + signature)
        assertRejected("no signature", "$header.$payload.")
        assertRejected("payload of another token", "$header.$otherPayload.$signature")
        assertRejected("with the Bearer prefix", "Bearer $valid")
        assertRejected("HS256", signed(JWSAlgorithm.HS256))
        assertRejected("HS384", signed(JWSAlgorithm.HS384))
    }

    @Test
    fun `there is no tolerance for an expired token`() {
        assertRejected("expired", signed { expirationTime(Date.from(Instant.now().minusSeconds(2))) })
    }

    @Test
    fun `a token without expiry is rejected`() {
        assertRejected("without expiry", signed { expirationTime(null) })
    }

    @Test
    fun `a token of another type is rejected`() {
        assertRejected("at+jwt", signed(type = "at+jwt"))
    }

    @Test
    fun `a token that says it is a JWT is accepted`() {
        assertTrue(jwtTokenUtil.validateToken(signed(type = "JWT"), user))
    }

    @Test
    fun `an invalid token does not match a user without username`() {
        assertFalse(jwtTokenUtil.validateToken("garbage", UserDto()))
    }

    @Test
    fun `malformed and null tokens yield no username`() {
        assertNull(jwtTokenUtil.getUsernameFromToken("not-a-jwt"))
        assertNull(jwtTokenUtil.getUsernameFromToken(""))
        assertNull(jwtTokenUtil.getUsernameFromToken(null))
    }

    @Test
    fun `refresh returns a valid token for the same user`() {
        val token = jwtTokenUtil.generateToken(user)

        val refreshed = jwtTokenUtil.refreshToken(token)

        assertNotNull(refreshed)
        assertEquals("john", jwtTokenUtil.getUsernameFromToken(refreshed))
        assertTrue(jwtTokenUtil.validateToken(refreshed, user))
    }

    @Test
    fun `refresh of an invalid token returns null`() {
        assertNull(jwtTokenUtil.refreshToken("garbage"))
        assertNull(jwtTokenUtil.refreshToken(null))
    }

    @Test
    fun `strong base64 secret is accepted`() {
        ReflectionTestUtils.setField(jwtTokenUtil, "secret", Base64.getEncoder().encodeToString(ByteArray(64)))

        assertDoesNotThrow { jwtTokenUtil.checkSecret() }
    }

    @Test
    fun `short, blank or non base64 secrets stop the startup without leaking the value`() {
        val tooShort = Base64.getEncoder().encodeToString(ByteArray(63))

        listOf("secret", "", tooShort, "not base64!").forEach { weak ->
            ReflectionTestUtils.setField(jwtTokenUtil, "secret", weak)

            val error = assertThrows<IllegalStateException> { jwtTokenUtil.checkSecret() }

            assertTrue(error.message!!.contains("JWT_SECRET"))
            if (weak.length > 10) assertFalse(error.message!!.contains(weak))
        }
    }

    private fun claims(change: JWTClaimsSet.Builder.() -> Unit = {}): JWTClaimsSet =
        JWTClaimsSet.Builder()
            .subject("john")
            .claim("created", Instant.now().toEpochMilli())
            .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
            .apply(change)
            .build()

    private fun signed(
        algorithm: JWSAlgorithm = JWSAlgorithm.HS512,
        key: ByteArray = Base64.getDecoder().decode(SECRET),
        type: String? = null,
        change: JWTClaimsSet.Builder.() -> Unit = {}
    ): String {
        val header = JWSHeader.Builder(algorithm).type(type?.let { JOSEObjectType(it) }).build()
        return SignedJWT(header, claims(change)).apply { sign(MACSigner(key)) }.serialize()
    }

    private fun assertRejected(name: String, token: String) {
        assertNull(jwtTokenUtil.getUsernameFromToken(token), name)
        assertFalse(jwtTokenUtil.validateToken(token, user), name)
        assertNull(jwtTokenUtil.refreshToken(token), name)
    }

    private companion object {
        /** The one of the test application.properties. */
        const val SECRET =
            "dGVzdC1vbmx5LXNlY3JldC1uZXZlci11c2UtaXQtb3V0c2lkZS10aGUtYXV0b21hdGVkLXRlc3RzLW9mLXRoaXMtcHJvamVjdA=="

        const val JJWT_TOKEN = "eyJhbGciOiJIUzUxMiJ9" +
            ".eyJleHAiOjQxMDI0NDQ4MDAsInN1YiI6ImpvaG4iLCJjcmVhdGVkIjoxNzY2NjIwODAwMTIzfQ" +
            ".PSVCSBIDOOGF2wIgLG5eET6HF4j2bmF_NGodnev7Q3W-IRQegiJIkftM058RzQZ-bPeoCTnGW-gVR03gj9Jb4Q"
    }
}
