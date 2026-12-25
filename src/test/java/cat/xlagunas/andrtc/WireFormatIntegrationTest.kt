package cat.xlagunas.andrtc

import cat.xlagunas.andrtc.support.ApiClient
import cat.xlagunas.andrtc.user.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.skyscreamer.jsonassert.JSONAssert
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

/**
 * The exact JSON that installed apps send and receive. It works on text and imports no JSON library's
 * classes, so that replacing the server's one cannot change what is expected here.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WireFormatIntegrationTest {

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var userRepository: UserRepository

    private val api by lazy { ApiClient(port) }

    private lateinit var anna: Account
    private lateinit var berta: Account

    private class Account(val username: String, val id: Long, val token: String)

    @BeforeEach
    fun setUp() {
        anna = newAccount("anna")
        berta = newAccount("berta")
    }

    // ---- answers -----------------------------------------------------------------------

    @Test
    fun `the session token is the only field of a login`() {
        val response = api.call(HttpMethod.POST, "/auth", registration(anna.username))

        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body).matches("""\{"token":"[\w-]+\.[\w-]+\.[\w-]+"}""")
    }

    @Test
    fun `a profile`() {
        val response = api.call(HttpMethod.GET, "/user/", token = anna.token)

        assertJson(
            """{"id":${anna.id},"username":"${anna.username}","firstname":"Test","lastname":"Übel",
                "email":"${anna.username}@example.com","profilePic":""}""",
            response
        )
    }

    @Test
    fun `contacts are written with their nulls`() {
        fun contacts(status: String) =
            """[{"id":${berta.id},"username":"${berta.username}","name":"Test Übel","email":"",
                "profilePic":null,"status":"$status"}]"""

        // Before asking her: a search leaves out existing contacts.
        assertJson(contacts("NONE"), api.call(HttpMethod.GET, "/contact/search/${berta.username}", token = anna.token))

        val request = api.call(HttpMethod.PUT, "/contact/${berta.id}", token = anna.token)

        assertThat(request.statusCode).isEqualTo(HttpStatus.CREATED)
        assertJson(contacts("REQUESTED"), api.call(HttpMethod.GET, "/contact/list", token = anna.token))
    }

    @Test
    fun `a call has its date in milliseconds`() {
        val before = System.currentTimeMillis()
        val response = api.call(HttpMethod.PUT, "/call/", """{"participants":[{"id":${berta.id}}]}""", anna.token)
        val after = System.currentTimeMillis()

        val call = Regex("""\{"callId":"([\w-]{36})","date":(\d+)}""").matchEntire(response.body!!)
        assertThat(call).describedAs(response.body).isNotNull()
        val (callId, date) = call!!.destructured
        assertThat(date.toLong()).isBetween(before, after)

        assertJson(
            """[{"id":${berta.id},"username":"${berta.username}","name":"${berta.username}","email":"",
                "profilePic":null,"status":null,"isStarter":false}]""",
            api.call(HttpMethod.GET, "/call/$callId/attendees", token = anna.token)
        )
    }

    @Test
    fun `a stun server has no credential fields`() {
        val response = api.call(HttpMethod.GET, "/call/ice-servers", token = anna.token)

        assertThat(response.body).contains("""{"urls":["stun:turn.test:3478"]}""")
    }

    @Test
    fun `an error has its time in milliseconds`() {
        val response = api.call(HttpMethod.GET, "/no-such-route", token = anna.token)

        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
        assertThat(response.body)
            .matches("""\{"timestamp":\d{13},"status":404,"error":"Not Found","path":"/no-such-route"}""")
    }

    @Test
    fun `a social error leaves out the missing suggestion`() {
        val response = api.call(HttpMethod.POST, "/auth/social", "{}")

        assertThat(response.body).isEqualTo("""{"code":"INVALID_REQUEST"}""")
    }

    @Test
    fun `health needs a session and says only that it is up`() {
        assertThat(api.call(HttpMethod.GET, "/actuator/health").statusCode).isEqualTo(HttpStatus.UNAUTHORIZED)

        assertJson("""{"status":"UP"}""", api.call(HttpMethod.GET, "/actuator/health", token = anna.token))
    }

    /** Java's own client: Spring's ones add an Accept header. */
    @Test
    fun `answers are JSON without asking for it`() {
        val request = HttpRequest.newBuilder(URI("http://localhost:$port/user/"))
            .header("Authorization", "Bearer ${anna.token}")
            .build()

        val response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding())

        assertThat(response.statusCode()).isEqualTo(200)
        assertThat(response.headers().allValues("Content-Type")).containsExactly("application/json")
    }

    // ---- requests ----------------------------------------------------------------------

    @Test
    fun `requests may have unknown fields, nulls, numbers as text and trailing text`() {
        listOf(
            ""","id":null,"profilePic":null}""",
            ""","unknown":{"a":[1]}}""",
            ""","id":"7"}""",
            ""","id":""}""",
            """} trailing""",
            """}{}"""
        ).forEach { ending ->
            assertThat(register(newUsername("user"), ending).statusCode).describedAs(ending).isEqualTo(HttpStatus.CREATED)
        }

        val call = api.call(
            HttpMethod.PUT, "/call/",
            """{"participants":[{"id":${berta.id},"relationStatus":null,"unknown":1}],"unknown":1}""", anna.token
        )
        assertThat(call.statusCode).isEqualTo(HttpStatus.OK)

        val pushToken = api.call(
            HttpMethod.PUT, "/token/",
            """{"value":"${UUID.randomUUID()}","platform":"ANDROID","unknown":1}""", anna.token
        )
        assertThat(pushToken.statusCode).isEqualTo(HttpStatus.OK)

        val social = api.call(HttpMethod.POST, "/auth/social", """{"provider":"other","idToken":"x","unknown":1} trailing""")
        assertThat(social.body).isEqualTo("""{"code":"UNSUPPORTED_PROVIDER"}""")
    }

    @Test
    fun `requests without a required field return 400`() {
        mapOf(
            "/call/" to listOf("{}", """{"participants":null}""", """{"participants":{"id":1}}"""),
            "/token/" to listOf("{}", """{"value":"x"}""", """{"value":"x","platform":null}"""),
            "/user/" to listOf("", "null", "[]")
        ).forEach { (path, bodies) ->
            bodies.forEach { body ->
                assertThat(api.call(HttpMethod.PUT, path, body, anna.token).statusCode)
                    .describedAs("$path $body")
                    .isEqualTo(HttpStatus.BAD_REQUEST)
            }
        }
    }

    @Test
    fun `a login without username or password returns 401`() {
        listOf("{}", """{"username":null,"password":null}""", """{"password":"pw"}""").forEach { body ->
            assertThat(api.call(HttpMethod.POST, "/auth", body).statusCode).describedAs(body)
                .isEqualTo(HttpStatus.UNAUTHORIZED)
        }
    }

    // ---- helpers -----------------------------------------------------------------------

    private fun newUsername(name: String) = "$name-" + UUID.randomUUID().toString().take(8)

    /** [ending] closes the object, after any extra fields. */
    private fun registration(username: String, ending: String = "}") =
        """{"username":"$username","password":"s3cret-pass","firstname":"Test","lastname":"Übel",""" +
            """"email":"$username@example.com"""" + ending

    private fun register(username: String, ending: String = "}") =
        api.call(HttpMethod.PUT, "/user/", registration(username, ending))

    private fun newAccount(name: String): Account {
        val username = newUsername(name)
        assertThat(register(username).statusCode).isEqualTo(HttpStatus.CREATED)
        val login = api.call(HttpMethod.POST, "/auth", registration(username)).body!!
        val token = Regex(""""token":"([^"]+)"""").find(login)!!.groupValues[1]
        return Account(username, userRepository.findUser(username).id, token)
    }

    private fun assertJson(expected: String, response: ResponseEntity<String>) {
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        JSONAssert.assertEquals(expected, response.body, true)
    }
}
