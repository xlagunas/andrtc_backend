package cat.xlagunas.andrtc.social

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SocialRegistrationIntegrationTest : SocialIntegrationTestBase() {

    @Test
    fun `registers and logs in`() {
        val subject = newSubject()
        val token = idToken(subject) { claim("picture", PICTURE) }

        val response = register(token, "typed-$subject", "Nom", "Cognom")

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body["status"].asText()).isEqualTo("AUTHENTICATED")
        val me = me(response.token)
        assertThat(me.status).isEqualTo(200)
        assertThat(me.body["username"].asText()).isEqualTo("typed-$subject")
        assertThat(me.body["firstname"].asText()).isEqualTo("Nom")
        assertThat(me.body["lastname"].asText()).isEqualTo("Cognom")
        assertThat(me.body["email"].asText()).isEqualTo("$subject@example.com")
        assertThat(me.body["profilePic"].asText()).isEqualTo(PICTURE)
    }

    @Test
    fun `an email in the body is ignored`() {
        val subject = newSubject()
        val body = registration(idToken(subject), "typed-$subject") + ("email" to "victim-$subject@example.com")

        val response = call(HttpMethod.POST, "/auth/social/register", body)

        assertThat(me(response.token).body["email"].asText()).isEqualTo("$subject@example.com")
    }

    @Test
    fun `names and username are trimmed`() {
        val subject = newSubject()

        val response = register(idToken(subject), "  typed-$subject ", " Nom ", " Cognom ")

        val me = me(response.token)
        assertThat(me.body["username"].asText()).isEqualTo("typed-$subject")
        assertThat(me.body["firstname"].asText()).isEqualTo("Nom")
        assertThat(me.body["lastname"].asText()).isEqualTo("Cognom")
    }

    @Test
    fun `the last name can be missing or blank`() {
        listOf(null, "  ").forEach { lastname ->
            val subject = newSubject()

            val response = register(idToken(subject), "typed-$subject", "Nom", lastname)

            assertThat(response.status).isEqualTo(200)
            assertThat(me(response.token).body["lastname"].asText()).isEmpty()
        }
    }

    @Test
    fun `a picture from another host is ignored`() {
        val subject = newSubject()
        val token = idToken(subject) { claim("picture", "https://example.com/me.png") }

        val response = register(token, "typed-$subject")

        assertThat(response.status).isEqualTo(200)
        assertThat(me(response.token).body["profilePic"].asText()).isEmpty()
    }

    @Test
    fun `invalid fields`() {
        val subject = newSubject()
        val token = idToken(subject)
        val long = "a".repeat(256)
        val valid = registration(token, "typed-$subject")

        listOf(
            valid - "username",
            valid + ("username" to "  "),
            valid - "firstname",
            valid + ("firstname" to " "),
            valid + ("username" to long),
            valid + ("firstname" to long),
            valid + ("lastname" to long),
            valid - "idToken",
            valid - "provider"
        ).forEach { body ->
            assertError(call(HttpMethod.POST, "/auth/social/register", body), 400, SocialErrorCode.INVALID_REQUEST)
        }
        assertError(call(HttpMethod.POST, "/auth/social/register", "{"), 400, SocialErrorCode.INVALID_REQUEST)
        assertThat(usersWithEmail(subject)).isZero()
    }

    @Test
    fun `a taken username brings a free one`() {
        val subject = newSubject()
        passwordUser("typed-$subject", "other-$subject@example.com")
        val token = idToken(subject)

        val refused = register(token, "typed-$subject")

        assertError(refused, 409, SocialErrorCode.USERNAME_TAKEN)
        val suggestion = refused.body["suggestion"]
        assertThat(suggestion["email"].asText()).isEqualTo("$subject@example.com")
        // The proposal is derived from what was typed, without the characters that proposals leave out.
        assertThat(suggestion["username"].asText()).matches("typed$subject(\\d{3})?")

        val accepted = register(token, suggestion["username"].asText())
        assertThat(accepted.status).isEqualTo(200)
    }

    @Test
    fun `an email in use is refused`() {
        val subject = newSubject()
        passwordUser("owner-$subject", "$subject@example.com")

        val response = register(idToken(subject), "typed-$subject")

        assertError(response, 409, SocialErrorCode.EMAIL_IN_USE)
        assertThat(usersWithEmail(subject)).isEqualTo(1)
        assertThat(count("SELECT COUNT(*) FROM USER_IDENTITY WHERE SUBJECT = ?", subject)).isZero()
    }

    @Test
    fun `an email that is not verified is refused`() {
        val subject = newSubject()

        val response = register(idToken(subject) { claim("email_verified", false) }, "typed-$subject")

        assertError(response, 403, SocialErrorCode.EMAIL_NOT_VERIFIED)
        assertThat(usersWithEmail(subject)).isZero()
    }

    @Test
    fun `registering a known identity logs in`() {
        val subject = newSubject()
        register(idToken(subject), "first-$subject")

        val response = register(idToken(subject), "second-$subject")

        assertThat(response.status).isEqualTo(200)
        assertThat(me(response.token).body["username"].asText()).isEqualTo("first-$subject")
        assertThat(usersWithEmail(subject)).isEqualTo(1)
    }

    @Test
    fun `the token cannot be used twice`() {
        val subject = newSubject()
        val token = idToken(subject)
        assertThat(register(token, "typed-$subject").status).isEqualTo(200)

        assertError(register(token, "again-$subject"), 401, SocialErrorCode.INVALID_TOKEN)
        assertThat(usersWithEmail(subject)).isEqualTo(1)
    }

    @Test
    fun `contact search finds the new user`() {
        val subject = newSubject()
        register(idToken(subject), "typed-$subject", "First$subject", "Last$subject")
        val searcher = "searcher-" + newSubject()
        passwordUser(searcher)
        val session = passwordLogin(searcher).token

        listOf("typed-$subject", "First$subject", "Last$subject").forEach { term ->
            val found = call(HttpMethod.GET, "/contact/search/$term", session = session)

            assertThat(found.body.map { it["username"].asText() }).describedAs(term).containsExactly("typed-$subject")
        }
    }

    @Test
    fun `cannot log in with a password`() {
        val subject = newSubject()
        assertThat(register(idToken(subject), "typed-$subject").status).isEqualTo(200)

        assertThat(passwordLogin("typed-$subject").status).isEqualTo(401)
        assertThat(passwordLogin("typed-$subject", "").status).isEqualTo(401)
    }

    @Test
    fun `same identity twice at once`() {
        repeat(ROUNDS) {
            val subject = newSubject()
            val tokens = listOf(idToken(subject), idToken(subject))

            val responses = atOnce(
                { register(tokens[0], "one-$subject") },
                { register(tokens[1], "two-$subject") }
            )

            assertThat(responses.map { it.status }).containsExactly(200, 200)
            assertThat(usersWithEmail(subject)).isEqualTo(1)
            assertThat(count("SELECT COUNT(*) FROM USER_IDENTITY WHERE SUBJECT = ?", subject)).isEqualTo(1)
        }
    }

    @Test
    fun `same username twice at once`() {
        repeat(ROUNDS) {
            val first = newSubject()
            val second = newSubject()
            val tokens = listOf(idToken(first), idToken(second))
            val username = "same-$first"

            val responses = atOnce({ register(tokens[0], username) }, { register(tokens[1], username) })

            assertThat(responses.map { it.status }).containsExactlyInAnyOrder(200, 409)
            assertError(responses.first { it.status == 409 }, 409, SocialErrorCode.USERNAME_TAKEN)
            assertThat(usersWithEmail(first) + usersWithEmail(second)).isEqualTo(1)
            assertThat(
                count(
                    "SELECT COUNT(*) FROM USER u LEFT JOIN USER_IDENTITY i ON i.USER_ID = u.ID " +
                        "WHERE u.EMAIL IN (?, ?) AND i.ID IS NULL",
                    "$first@example.com", "$second@example.com"
                )
            ).isZero()
        }
    }

    private fun registration(
        idToken: String,
        username: String,
        firstname: String = "Nom",
        lastname: String? = "Cognom"
    ): Map<String, String?> = mapOf(
        "provider" to "google", "idToken" to idToken,
        "username" to username, "firstname" to firstname, "lastname" to lastname
    )

    private fun register(idToken: String, username: String, firstname: String = "Nom", lastname: String? = "Cognom") =
        call(HttpMethod.POST, "/auth/social/register", registration(idToken, username, firstname, lastname))

    private fun usersWithEmail(subject: String) =
        count("SELECT COUNT(*) FROM USER WHERE EMAIL = ?", "$subject@example.com")

    private fun <T> atOnce(vararg calls: () -> T): List<T> {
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

    private companion object {
        const val PICTURE = "https://lh3.googleusercontent.com/a/me"
        const val ROUNDS = 10
    }
}
