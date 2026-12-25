package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.push.PushNotificationService
import cat.xlagunas.andrtc.user.UserDto
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.util.ReflectionTestUtils
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.Base64
import java.util.UUID

/**
 * Exercises the real filter chain (security config + JWT filter + controllers + MariaDB),
 * only replacing the outgoing push notifications.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Value("\${jwt.header}")
    private lateinit var tokenHeader: String

    @Value("\${jwt.secret}")
    private lateinit var jwtSecret: String

    @MockitoBean
    private lateinit var pushNotificationService: PushNotificationService

    // ---- public vs protected endpoints -------------------------------------------------

    @Test
    fun `protected endpoint without token returns 401`() {
        mockMvc.perform(get("/user/"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `protected endpoints of every controller return 401 without token`() {
        mockMvc.perform(get("/contact/list")).andExpect(status().isUnauthorized)
        mockMvc.perform(put("/token/").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized)
        mockMvc.perform(put("/call/").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `garbage token returns 401`() {
        mockMvc.perform(get("/user/").header(tokenHeader, "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `token signed with a different secret returns 401`() {
        val username = registerUser().username
        val otherUtil = JwtTokenUtil().apply {
            ReflectionTestUtils.setField(this, "secret", Base64.getEncoder().encodeToString(ByteArray(64)))
            ReflectionTestUtils.setField(this, "expiration", 3600L)
        }
        val forged = otherUtil.generateToken(UserDto(username = username))

        mockMvc.perform(get("/user/").header(tokenHeader, "Bearer $forged"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `expired token returns 401`() {
        val username = registerUser().username
        val expiredUtil = JwtTokenUtil().apply {
            ReflectionTestUtils.setField(this, "secret", jwtSecret)
            ReflectionTestUtils.setField(this, "expiration", -60L)
        }
        val expired = expiredUtil.generateToken(UserDto(username = username))

        mockMvc.perform(get("/user/").header(tokenHeader, "Bearer $expired"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `user registration is public`() {
        val credentials = newCredentials()

        mockMvc.perform(
            put("/user/").contentType(MediaType.APPLICATION_JSON).content(registrationBody(credentials))
        ).andExpect(status().isCreated)
    }

    // ---- login -------------------------------------------------------------------------

    @Test
    fun `login with valid credentials returns a token that grants access`() {
        val credentials = registerUser()
        val token = login(credentials)

        mockMvc.perform(get("/user/").header(tokenHeader, "Bearer $token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.username").value(credentials.username))
            .andExpect(jsonPath("$.password").doesNotExist())
    }

    @Test
    fun `token is also accepted without the Bearer prefix`() {
        val credentials = registerUser()
        val token = login(credentials)

        mockMvc.perform(get("/user/").header(tokenHeader, token))
            .andExpect(status().isOk)
    }

    @Test
    fun `login with wrong password is rejected`() {
        val credentials = registerUser()

        mockMvc.perform(
            post("/auth").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(credentials.username, "wrong-password"))
        ).andExpect(status().is4xxClientError)
    }

    @Test
    fun `login with unknown user is rejected`() {
        mockMvc.perform(
            post("/auth").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody("nobody-${UUID.randomUUID()}", "whatever"))
        ).andExpect(status().is4xxClientError)
    }

    // ---- refresh -----------------------------------------------------------------------

    @Test
    fun `refresh returns a new token that is usable`() {
        val credentials = registerUser()
        val token = login(credentials)

        val body = mockMvc.perform(get("/refresh").header(tokenHeader, token))
            .andExpect(status().isOk)
            .andReturn().response.contentAsString
        val refreshed = objectMapper.readTree(body)["token"].asText()

        mockMvc.perform(get("/user/").header(tokenHeader, "Bearer $refreshed"))
            .andExpect(status().isOk)
    }

    // ---- contract with the Android client (it always uses a trailing slash) -------------

    @Test
    fun `login and refresh answer on the trailing-slash routes used by the Android app`() {
        val credentials = registerUser()

        val loginBody = mockMvc.perform(
            post("/auth/").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(credentials.username, credentials.password))
        ).andExpect(status().isOk)
            .andReturn().response.contentAsString
        val token = objectMapper.readTree(loginBody)["token"].asText()

        mockMvc.perform(get("/refresh/").header(tokenHeader, token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.token").isNotEmpty)
    }

    @Test
    fun `login with the trailing slash and wrong credentials is rejected, not a 404`() {
        mockMvc.perform(
            post("/auth/").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody("nobody-${UUID.randomUUID()}", "whatever"))
        ).andExpect(status().isUnauthorized)
    }

    // ---- helpers -----------------------------------------------------------------------

    private data class Credentials(val username: String, val password: String)

    private fun newCredentials() = Credentials(
        username = "user-" + UUID.randomUUID().toString().take(12),
        password = "s3cret-pass"
    )

    private fun registrationBody(c: Credentials) = objectMapper.writeValueAsString(
        mapOf(
            "username" to c.username,
            "password" to c.password,
            "firstname" to "Test",
            "lastname" to "User",
            "email" to "${c.username}@example.com"
        )
    )

    private fun loginBody(username: String, password: String) =
        objectMapper.writeValueAsString(mapOf("username" to username, "password" to password))

    private fun registerUser(): Credentials {
        val credentials = newCredentials()
        mockMvc.perform(
            put("/user/").contentType(MediaType.APPLICATION_JSON).content(registrationBody(credentials))
        ).andExpect(status().isCreated)
        return credentials
    }

    private fun login(c: Credentials): String {
        val body = mockMvc.perform(
            post("/auth").contentType(MediaType.APPLICATION_JSON).content(loginBody(c.username, c.password))
        ).andExpect(status().isOk)
            .andReturn().response.contentAsString
        return objectMapper.readTree(body)["token"].asText()
    }
}
