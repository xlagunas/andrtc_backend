package cat.xlagunas.andrtc

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserDto
import cat.xlagunas.andrtc.user.UserRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import java.util.UUID

/**
 * Runs on a real port: errors go through a second dispatch to `/error`, which MockMvc does not perform,
 * so only a real server shows the status that clients receive.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorStatusIntegrationTest {

    @Autowired
    private lateinit var restTemplate: TestRestTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired
    private lateinit var userRepository: UserRepository

    @Test
    fun `registering a taken username returns 409`() {
        val username = register()

        val response = call(HttpMethod.PUT, "/user/", user(username, email = "other-$username@example.com"))

        assertThat(response.statusCode).isEqualTo(HttpStatus.CONFLICT)
        assertExposesNoInternals(response)
    }

    @Test
    fun `malformed JSON returns 400`() {
        val response = call(HttpMethod.PUT, "/user/", "{")

        assertThat(response.statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
        assertExposesNoInternals(response)
    }

    @Test
    fun `unknown route with a valid token returns 404`() {
        val response = call(HttpMethod.GET, "/no-such-route", token = login(register()))

        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
        assertExposesNoInternals(response)
    }

    @Test
    fun `without a token every route that is not public returns 401`() {
        listOf("/user/", "/contact/list", "/no-such-route", "/error", "/actuator/health").forEach { path ->
            assertThat(call(HttpMethod.GET, path).statusCode).describedAs(path).isEqualTo(HttpStatus.UNAUTHORIZED)
        }
    }

    @Test
    fun `wrong credentials return 401`() {
        val response = call(HttpMethod.POST, "/auth", user(register(), password = "wrong"))

        assertThat(response.statusCode).isEqualTo(HttpStatus.UNAUTHORIZED)
    }

    @Test
    fun `refreshing without a valid token returns 401`() {
        listOf(null, "not-a-jwt").forEach { token ->
            assertThat(call(HttpMethod.GET, "/refresh", token = token).statusCode).isEqualTo(HttpStatus.UNAUTHORIZED)
        }
    }

    @Test
    fun `token of a user that no longer exists returns 401`() {
        val token = jwtTokenUtil.generateToken(UserDto(username = "deleted-" + UUID.randomUUID()))

        assertThat(call(HttpMethod.GET, "/user/", token = token).statusCode).isEqualTo(HttpStatus.UNAUTHORIZED)
    }

    @Test
    fun `registering without a password returns 400 and creates nothing`() {
        val username = "user-" + UUID.randomUUID().toString().take(12)
        val withoutPassword = objectMapper.writeValueAsString(
            mapOf("username" to username, "firstname" to "Test", "lastname" to "User", "email" to "$username@example.com")
        )

        assertThat(call(HttpMethod.PUT, "/user/", withoutPassword).statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
        assertThat(call(HttpMethod.PUT, "/user/", user(username)).statusCode).isEqualTo(HttpStatus.CREATED)
    }

    @Test
    fun `registering with a blank password returns 400 and creates nothing`() {
        val username = "user-" + UUID.randomUUID().toString().take(12)

        listOf("", "   ").forEach { password ->
            assertThat(call(HttpMethod.PUT, "/user/", user(username, password)).statusCode)
                .isEqualTo(HttpStatus.BAD_REQUEST)
        }
        assertThat(call(HttpMethod.PUT, "/user/", user(username)).statusCode).isEqualTo(HttpStatus.CREATED)
    }

    @Test
    fun `changing to a blank password returns 400 and keeps the old one`() {
        val username = register()
        val token = login(username)

        listOf("", "   ").forEach { password ->
            val body = objectMapper.writeValueAsString(mapOf("password" to password))
            assertThat(call(HttpMethod.POST, "/user/password", body, token).statusCode)
                .isEqualTo(HttpStatus.BAD_REQUEST)
        }
        assertThat(call(HttpMethod.POST, "/auth", user(username)).statusCode).isEqualTo(HttpStatus.OK)
    }

    @Test
    fun `a user without password cannot log in`() {
        val username = "user-" + UUID.randomUUID().toString().take(12)
        userRepository.insertUser(
            User(username, "Test", "User", "$username@example.com", null, password = null, modifiedDate = null, socialLogin = true)
        )

        listOf(
            user(username, password = "x"),
            user(username, password = ""),
            objectMapper.writeValueAsString(mapOf("username" to username))
        ).forEach { body ->
            assertThat(call(HttpMethod.POST, "/auth", body).statusCode).describedAs(body).isEqualTo(HttpStatus.UNAUTHORIZED)
        }
    }

    private fun assertExposesNoInternals(response: ResponseEntity<String>) {
        val fields = objectMapper.readTree(response.body).fieldNames().asSequence().toSet()
        assertThat(fields).containsExactlyInAnyOrder("timestamp", "status", "error", "path")
    }

    private fun register(): String {
        val username = "user-" + UUID.randomUUID().toString().take(12)
        assertThat(call(HttpMethod.PUT, "/user/", user(username)).statusCode).isEqualTo(HttpStatus.CREATED)
        return username
    }

    private fun login(username: String): String =
        objectMapper.readTree(call(HttpMethod.POST, "/auth", user(username)).body)["token"].asText()

    private fun user(username: String, password: String = "s3cret-pass", email: String = "$username@example.com") =
        objectMapper.writeValueAsString(
            mapOf(
                "username" to username, "password" to password,
                "firstname" to "Test", "lastname" to "User", "email" to email
            )
        )

    private fun call(method: HttpMethod, path: String, body: String? = null, token: String? = null) =
        restTemplate.exchange(
            path,
            method,
            HttpEntity(body, HttpHeaders().apply {
                contentType = MediaType.APPLICATION_JSON
                token?.let { set(HttpHeaders.AUTHORIZATION, "Bearer $it") }
            }),
            String::class.java
        )
}
