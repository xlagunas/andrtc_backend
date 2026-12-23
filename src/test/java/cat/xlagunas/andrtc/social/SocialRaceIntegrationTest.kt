package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.support.FakeGoogle
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.transaction.support.TransactionTemplate

/** Another request registers the same identity right around the moment this one looks up the email. */
class SocialRaceIntegrationTest : SocialIntegrationTestBase() {

    @Autowired
    private lateinit var nonceService: NonceService

    @Autowired
    private lateinit var identityRepository: IdentityRepository

    @Autowired
    private lateinit var userService: UserService

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Test
    fun `registering logs in when the other request finishes just before the email is looked up`() {
        val subject = newSubject()
        val service = service(beforeEmailLookup = { registerElsewhere(subject) })

        assertThat(service.register(registration(subject)).status).isEqualTo(SocialStatus.AUTHENTICATED)
        assertOneUser(subject)
    }

    @Test
    fun `registering logs in when the other request finishes just after the email is looked up`() {
        val subject = newSubject()
        val service = service(afterEmailLookup = { registerElsewhere(subject) })

        assertThat(service.register(registration(subject)).status).isEqualTo(SocialStatus.AUTHENTICATED)
        assertOneUser(subject)
    }

    @Test
    fun `logging in works when another request registers just before the email is looked up`() {
        val subject = newSubject()
        val service = service(beforeEmailLookup = { registerElsewhere(subject) })

        val result = service.login(SocialRequest("google", idToken(subject)))

        assertThat(result.status).isEqualTo(SocialStatus.AUTHENTICATED)
    }

    /** The real service, except that the other request runs around its first look at the email. */
    private fun service(beforeEmailLookup: () -> Unit = {}, afterEmailLookup: () -> Unit = {}): SocialService {
        var first = true
        val users = object : UserRepository by userRepository {
            override fun emailExists(email: String): Boolean {
                if (!first) return userRepository.emailExists(email)
                first = false
                beforeEmailLookup()
                return userRepository.emailExists(email).also { afterEmailLookup() }
            }
        }
        return SocialService(
            mapOf("google" to GoogleIdTokenVerifier(listOf(FakeGoogle.CLIENT_ID), google.jwkSetUri)),
            nonceService, identityRepository, UsernameProposer(users), users, userService, jwtTokenUtil,
            transactionTemplate
        )
    }

    private fun registerElsewhere(subject: String) {
        val response = call(HttpMethod.POST, "/auth/social/register", registration(subject, "other-$subject"))
        assertThat(response.status).isEqualTo(200)
    }

    private fun registration(subject: String, username: String = "typed-$subject") =
        SocialRegistration("google", idToken(subject), username, "Nom", "Cognom")

    private fun assertOneUser(subject: String) {
        assertThat(count("SELECT COUNT(*) FROM USER WHERE EMAIL = ?", "$subject@example.com")).isEqualTo(1)
        assertThat(count("SELECT COUNT(*) FROM USER_IDENTITY WHERE SUBJECT = ?", subject)).isEqualTo(1)
    }
}
