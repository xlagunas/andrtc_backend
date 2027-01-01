package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.support.FakeGoogle
import cat.xlagunas.andrtc.user.UserService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.transaction.support.TransactionTemplate

class SocialLinkIntegrationTest : SocialIntegrationTestBase() {

    @Autowired
    private lateinit var nonceService: NonceService

    @Autowired
    private lateinit var userService: UserService

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Test
    fun `after EMAIL_IN_USE, a password login links with the same token`() {
        val subject = newSubject()
        val userId = passwordUser("owner-$subject", "$subject@example.com")
        val token = idToken(subject)
        assertError(socialLogin(token), 409, SocialErrorCode.EMAIL_IN_USE)

        val login = passwordLogin("owner-$subject")
        assertThat(login.status).isEqualTo(200)
        assertThat(link(token, login.token).status).isEqualTo(204)

        val social = socialLogin(idToken(subject))
        assertThat(social.body["status"].asString()).isEqualTo("AUTHENTICATED")
        assertThat(me(social.token).body["id"].asLong()).isEqualTo(userId)
    }

    @Test
    fun `the password still works after linking`() {
        val user = newLoggedInUser()

        assertThat(link(idToken(newSubject()), user.session).status).isEqualTo(204)

        assertThat(passwordLogin(user.username).status).isEqualTo(200)
    }

    @Test
    fun `linking marks the user as having social login and keeps the password`() {
        val user = newLoggedInUser()
        assertThat(userRepository.findUser(user.id).socialLogin).isFalse()

        link(idToken(newSubject()), user.session)

        assertThat(userRepository.findUser(user.id).socialLogin).isTrue()
        assertThat(userRepository.findUser(user.id).password).isNotBlank()
    }

    @Test
    fun `a refused link leaves the user without social login`() {
        val subject = newSubject()
        googleUser(subject)
        val user = newLoggedInUser()

        link(idToken(subject), user.session)

        assertThat(userRepository.findUser(user.id).socialLogin).isFalse()
    }

    @Test
    fun `needs a session`() {
        val subject = newSubject()

        assertThat(link(idToken(subject), session = null).status).isEqualTo(401)

        assertThat(identities(subject)).isZero()
    }

    @Test
    fun `linking the same account again returns 204`() {
        val subject = newSubject()
        val user = newLoggedInUser()
        link(idToken(subject), user.session)

        assertThat(link(idToken(subject), user.session).status).isEqualTo(204)

        assertThat(identities(subject)).isEqualTo(1)
    }

    @Test
    fun `an account linked to somebody else is refused`() {
        val subject = newSubject()
        googleUser(subject)

        val response = link(idToken(subject), newLoggedInUser().session)

        assertError(response, 409, SocialErrorCode.IDENTITY_IN_USE)
    }

    @Test
    fun `a second Google account is refused`() {
        val user = newLoggedInUser()
        link(idToken(newSubject()), user.session)
        val second = newSubject()

        val response = link(idToken(second), user.session)

        assertError(response, 409, SocialErrorCode.ALREADY_LINKED)
        assertThat(identities(second)).isZero()
    }

    @Test
    fun `the email can be different or not verified`() {
        val user = newLoggedInUser()
        val token = idToken(newSubject()) { claim("email_verified", false) }

        assertThat(link(token, user.session).status).isEqualTo(204)

        assertThat(me(user.session).body["email"].asString()).isEqualTo("${user.username}@example.com")
    }

    @Test
    fun `linking fills an empty picture and keeps a custom one`() {
        val empty = newLoggedInUser()
        val custom = newLoggedInUser(picture = "https://example.com/me.png")

        listOf(empty, custom).forEach {
            link(idToken(newSubject()) { claim("picture", GOOGLE_PICTURE) }, it.session)
        }

        assertThat(picture(empty.id)).isEqualTo(GOOGLE_PICTURE)
        assertThat(picture(custom.id)).isEqualTo("https://example.com/me.png")
    }

    @Test
    fun `a refused link does not spend the token`() {
        val subject = newSubject()
        googleUser(subject)
        val token = idToken(subject)
        assertError(link(token, newLoggedInUser().session), 409, SocialErrorCode.IDENTITY_IN_USE)

        assertThat(socialLogin(token).status).isEqualTo(200)
    }

    @Test
    fun `a successful link spends the token`() {
        val user = newLoggedInUser()
        val token = idToken(newSubject())
        link(token, user.session)

        assertError(socialLogin(token), 401, SocialErrorCode.INVALID_TOKEN)
    }

    @Test
    fun `a malformed body is an invalid request`() {
        val response = call(HttpMethod.POST, "/user/identities", "{", newLoggedInUser().session)

        assertError(response, 400, SocialErrorCode.INVALID_REQUEST)
    }

    @Test
    fun `the same link finishing between the two checks is not a conflict`() {
        val subject = newSubject()
        val user = newLoggedInUser()
        assertThat(link(idToken(subject), user.session).status).isEqualTo(204)
        // The first look at the identity happened just before the other request committed it.
        val lateReader = spy(IdentityRepository(jdbcTemplate))
        doReturn(null).doCallRealMethod().`when`(lateReader).findUserId("google", subject)
        val service = SocialService(
            mapOf("google" to GoogleIdTokenVerifier(listOf(FakeGoogle.CLIENT_ID), google.jwkSetUri)),
            nonceService, lateReader, UsernameProposer(userRepository),
            userRepository, userService, jwtTokenUtil, transactionTemplate
        )

        service.link(user.id, SocialRequest("google", idToken(subject)))

        assertThat(identities(subject)).isEqualTo(1)
    }

    @Test
    fun `the same link twice at once`() {
        repeat(ROUNDS) {
            val subject = newSubject()
            val user = newLoggedInUser()
            val tokens = listOf(idToken(subject), idToken(subject))

            val responses = atOnce({ link(tokens[0], user.session) }, { link(tokens[1], user.session) })

            assertThat(responses.map { it.status }).containsExactly(204, 204)
            assertThat(identities(subject)).isEqualTo(1)
        }
    }

    @Test
    fun `two users linking the same account at once`() {
        repeat(ROUNDS) {
            val subject = newSubject()
            val users = listOf(newLoggedInUser(), newLoggedInUser())
            val tokens = listOf(idToken(subject), idToken(subject))

            val responses = atOnce({ link(tokens[0], users[0].session) }, { link(tokens[1], users[1].session) })

            assertThat(responses.map { it.status }).containsExactlyInAnyOrder(204, 409)
            assertError(responses.first { it.status == 409 }, 409, SocialErrorCode.IDENTITY_IN_USE)
            assertThat(identities(subject)).isEqualTo(1)
            // Only the one who got the account is marked.
            assertThat(users.map { userRepository.findUser(it.id).socialLogin }).containsExactlyInAnyOrder(true, false)
        }
    }

    @Test
    fun `one user linking two accounts at once`() {
        repeat(ROUNDS) {
            val subjects = listOf(newSubject(), newSubject())
            val user = newLoggedInUser()
            val tokens = subjects.map { idToken(it) }

            val responses = atOnce({ link(tokens[0], user.session) }, { link(tokens[1], user.session) })

            assertThat(responses.map { it.status }).containsExactlyInAnyOrder(204, 409)
            assertError(responses.first { it.status == 409 }, 409, SocialErrorCode.ALREADY_LINKED)
            assertThat(identities(subjects[0]) + identities(subjects[1])).isEqualTo(1)
        }
    }

    private data class LoggedIn(val id: Long, val username: String, val session: String)

    private fun newLoggedInUser(picture: String? = null): LoggedIn {
        val username = "u-" + newSubject()
        val id = passwordUser(username, picture = picture)
        return LoggedIn(id, username, passwordLogin(username).token)
    }

    private fun link(idToken: String, session: String?) = call(
        HttpMethod.POST, "/user/identities", mapOf("provider" to "google", "idToken" to idToken), session
    )

    private fun identities(subject: String) = count("SELECT COUNT(*) FROM USER_IDENTITY WHERE SUBJECT = ?", subject)

    private companion object {
        const val GOOGLE_PICTURE = "https://lh3.googleusercontent.com/a/me"
        const val ROUNDS = 10
    }
}
