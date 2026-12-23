package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.support.FakeGoogle
import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.nimbusds.jwt.JWTClaimsSet
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Social login is turned on, with [FakeGoogle] in the place of Google. Every test makes its own users. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class SocialIntegrationTestBase {

    @Autowired
    protected lateinit var mockMvc: MockMvc

    @Autowired
    protected lateinit var objectMapper: ObjectMapper

    @Autowired
    protected lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    protected lateinit var userRepository: UserRepository

    @Autowired
    protected lateinit var passwordEncoder: PasswordEncoder

    protected data class Response(val status: Int, val body: JsonNode) {
        val code: String? get() = body["code"]?.asText()
        val token: String get() = body["token"].asText()
    }

    protected fun newSubject() = "s" + UUID.randomUUID().toString().replace("-", "").take(12)

    protected fun call(method: HttpMethod, path: String, body: Any? = null, session: String? = null): Response {
        val request = MockMvcRequestBuilders.request(method, path).contentType(MediaType.APPLICATION_JSON)
        body?.let { request.content(it as? String ?: objectMapper.writeValueAsString(it)) }
        session?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        val response = mockMvc.perform(request).andReturn().response
        val text = response.getContentAsString(Charsets.UTF_8)
        return Response(response.status, objectMapper.readTree(text.ifBlank { "{}" }))
    }

    protected fun nonce(): String = call(HttpMethod.POST, "/auth/social/nonce").body["nonce"].asText()

    /** An ID token with a nonce of ours, as the app would get it. */
    protected fun idToken(subject: String, claims: JWTClaimsSet.Builder.() -> Unit = {}) =
        google.token(nonce(), subject, claims = claims)

    protected fun socialLogin(idToken: String) =
        call(HttpMethod.POST, "/auth/social", mapOf("provider" to "google", "idToken" to idToken))

    protected fun passwordLogin(username: String, password: String = PASSWORD) =
        call(HttpMethod.POST, "/auth", mapOf("username" to username, "password" to password))

    protected fun me(session: String) = call(HttpMethod.GET, "/user/", session = session)

    /** A user registered with a password. */
    protected fun passwordUser(
        username: String = "u-" + newSubject(),
        email: String = "$username@example.com",
        picture: String? = null
    ): Long = userRepository.insertUser(
        User(username, "Test", "User", email, picture, password = PASSWORD, modifiedDate = null)
    )

    /** A user who registered with Google, so without a password. */
    protected fun googleUser(subject: String, picture: String? = null): Long {
        val id = userRepository.insertUser(
            User(subject, "Test", "User", "$subject@example.com", picture, password = null, modifiedDate = null, socialLogin = true)
        )
        jdbcTemplate.update(
            "INSERT INTO USER_IDENTITY (USER_ID, PROVIDER, SUBJECT) VALUES (?, 'google', ?)", id, subject
        )
        return id
    }

    protected fun count(sql: String, vararg args: Any): Int =
        jdbcTemplate.queryForObject(sql, Int::class.javaObjectType, *args)!!

    protected fun picture(userId: Long): String? = userRepository.findUser(userId).profilePic

    protected fun <T> atOnce(vararg calls: () -> T): List<T> {
        val pool = Executors.newFixedThreadPool(calls.size)
        try {
            val start = CountDownLatch(1)
            val results = calls.map { call -> pool.submit<T> { start.await(); call() } }
            start.countDown()
            return results.map { it.get(30, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    protected fun assertError(response: Response, status: Int, code: SocialErrorCode) {
        assertThat(response.status to response.code).isEqualTo(status to code.name)
    }

    companion object {
        const val PASSWORD = "s3cret-pass"

        val google = FakeGoogle()

        @JvmStatic
        @DynamicPropertySource
        fun socialProperties(registry: DynamicPropertyRegistry) {
            registry.add("social.google.client-ids") { FakeGoogle.CLIENT_ID }
            registry.add("social.google.jwk-set-uri") { google.jwkSetUri }
        }
    }
}
