package cat.xlagunas.andrtc.social

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod

class SocialLoginIntegrationTest : SocialIntegrationTestBase() {

    @Test
    fun `nonce needs no session`() {
        val first = call(HttpMethod.POST, "/auth/social/nonce")
        val second = call(HttpMethod.POST, "/auth/social/nonce")

        assertThat(first.status).isEqualTo(200)
        assertThat(first.body["nonce"].asString()).isNotBlank().isNotEqualTo(second.body["nonce"].asString())
    }

    @Test
    fun `a new user gets a suggestion`() {
        val subject = newSubject()

        val response = socialLogin(idToken(subject) { claim("picture", "$GOOGLE_PICTURE/a") })

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body["status"].asString()).isEqualTo("REGISTRATION_REQUIRED")
        assertThat(response.body.has("token")).isFalse()
        val suggestion = response.body["suggestion"]
        assertThat(suggestion["username"].asString()).isEqualTo(subject)
        assertThat(suggestion["firstname"].asString()).isEqualTo("Anna")
        assertThat(suggestion["lastname"].asString()).isEqualTo("Puig")
        assertThat(suggestion["email"].asString()).isEqualTo("$subject@example.com")
        assertThat(suggestion["profilePic"].asString()).isEqualTo("$GOOGLE_PICTURE/a")
        assertThat(count("SELECT COUNT(*) FROM USER WHERE EMAIL = ?", "$subject@example.com")).isZero()
    }

    @Test
    fun `a suggestion is written with its nulls`() {
        val response = socialLogin(idToken(newSubject()) { claim("family_name", null) })

        val suggestion = response.body["suggestion"]
        listOf("lastname", "profilePic").forEach { field ->
            assertThat(suggestion.has(field)).describedAs(field).isTrue()
            assertThat(suggestion[field].isNull).describedAs(field).isTrue()
        }
    }

    @Test
    fun `a known user gets a session`() {
        val subject = newSubject()
        googleUser(subject)

        val response = socialLogin(idToken(subject))

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body["status"].asString()).isEqualTo("AUTHENTICATED")
        val me = me(response.token)
        assertThat(me.status).isEqualTo(200)
        assertThat(me.body["username"].asString()).isEqualTo(subject)
    }

    @Test
    fun `the token can be sent again until it succeeds`() {
        val newToken = idToken(newSubject())
        repeat(2) {
            assertThat(socialLogin(newToken).body["status"].asString()).isEqualTo("REGISTRATION_REQUIRED")
        }

        val subject = newSubject()
        googleUser(subject)
        val knownToken = idToken(subject)
        assertThat(socialLogin(knownToken).status).isEqualTo(200)
        assertError(socialLogin(knownToken), 401, SocialErrorCode.INVALID_TOKEN)
    }

    @Test
    fun `an email in use is reported before the form`() {
        val username = "u-" + newSubject()
        passwordUser(username, "$username@example.com")

        listOf("$username@example.com", "$username@EXAMPLE.com".uppercase()).forEach { email ->
            val response = socialLogin(idToken(newSubject()) { claim("email", email) })

            assertError(response, 409, SocialErrorCode.EMAIL_IN_USE)
        }
    }

    @Test
    fun `an email that is not verified is refused`() {
        val unverified = socialLogin(idToken(newSubject()) { claim("email_verified", false) })
        val missing = socialLogin(idToken(newSubject()) { claim("email", null) })

        assertError(unverified, 403, SocialErrorCode.EMAIL_NOT_VERIFIED)
        assertError(missing, 403, SocialErrorCode.EMAIL_NOT_VERIFIED)
    }

    @Test
    fun `a known user does not need a verified email`() {
        val subject = newSubject()
        googleUser(subject)

        val response = socialLogin(idToken(subject) { claim("email_verified", false) })

        assertThat(response.status).isEqualTo(200)
    }

    @Test
    fun `a nonce that is not ours is refused`() {
        val subject = newSubject()
        googleUser(subject)

        assertError(socialLogin(google.token("made-up", subject)), 401, SocialErrorCode.INVALID_TOKEN)
    }

    @Test
    fun `a nonce that is not ours is refused for a new user too`() {
        assertError(socialLogin(google.token("made-up", newSubject())), 401, SocialErrorCode.INVALID_TOKEN)
    }

    @Test
    fun `login updates a Google picture and keeps a custom one`() {
        val subject = newSubject()
        val userId = googleUser(subject)

        socialLogin(idToken(subject) { claim("picture", "$GOOGLE_PICTURE/first") })
        assertThat(picture(userId)).isEqualTo("$GOOGLE_PICTURE/first")

        socialLogin(idToken(subject) { claim("picture", "$GOOGLE_PICTURE/second") })
        assertThat(picture(userId)).isEqualTo("$GOOGLE_PICTURE/second")

        socialLogin(idToken(subject))
        assertThat(picture(userId)).isEqualTo("$GOOGLE_PICTURE/second")

        userRepository.updateProfilePic(userId, "https://example.com/me.png")
        socialLogin(idToken(subject) { claim("picture", "$GOOGLE_PICTURE/third") })
        assertThat(picture(userId)).isEqualTo("https://example.com/me.png")
    }

    @Test
    fun `bad requests`() {
        listOf(
            mapOf("idToken" to "x"),
            mapOf("provider" to " ", "idToken" to "x"),
            mapOf("provider" to "google"),
            mapOf("provider" to "google", "idToken" to ""),
            "{"
        ).forEach { body ->
            assertError(call(HttpMethod.POST, "/auth/social", body), 400, SocialErrorCode.INVALID_REQUEST)
        }

        val apple = call(HttpMethod.POST, "/auth/social", mapOf("provider" to "apple", "idToken" to "x"))
        assertError(apple, 400, SocialErrorCode.UNSUPPORTED_PROVIDER)
    }

    private companion object {
        const val GOOGLE_PICTURE = "https://lh3.googleusercontent.com"
    }
}
