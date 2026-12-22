package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.user.UserDto
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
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

    @Test
    fun `token signed with another secret is rejected`() {
        val forged = Jwts.builder()
            .setClaims(mapOf("sub" to "john", "created" to Instant.now().toEpochMilli()))
            .setExpiration(Date.from(Instant.now().plusSeconds(3600)))
            .signWith(SignatureAlgorithm.HS512, "another-secret")
            .compact()

        assertNull(jwtTokenUtil.getUsernameFromToken(forged))
        assertFalse(jwtTokenUtil.validateToken(forged, user))
    }

    @Test
    fun `unsigned token is rejected`() {
        val unsigned = Jwts.builder().setSubject("john").compact()

        assertNull(jwtTokenUtil.getUsernameFromToken(unsigned))
    }

    @Test
    fun `malformed and null tokens yield no username`() {
        assertNull(jwtTokenUtil.getUsernameFromToken("not-a-jwt"))
        assertNull(jwtTokenUtil.getUsernameFromToken(""))
        assertNull(jwtTokenUtil.getUsernameFromToken(null))
    }

    @Test
    fun `tampered payload is rejected`() {
        val parts = jwtTokenUtil.generateToken(user).split(".")
        val tampered = "${parts[0]}.${parts[1].reversed()}.${parts[2]}"

        assertNull(jwtTokenUtil.getUsernameFromToken(tampered))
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

    private companion object {
        const val SECRET = "test-secret"
    }
}
