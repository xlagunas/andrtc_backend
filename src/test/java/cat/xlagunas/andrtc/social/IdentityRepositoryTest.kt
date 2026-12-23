package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@SpringBootTest
@Transactional
class IdentityRepositoryTest {

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var userRepository: UserRepository

    private lateinit var identities: IdentityRepository
    private val subject = "Abc-" + UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        identities = IdentityRepository(jdbcTemplate)
    }

    @Test
    fun `an inserted identity is found both ways`() {
        val userId = newUser()

        identities.insert(userId, "google", subject)

        assertThat(identities.findUserId("google", subject)).isEqualTo(userId)
        assertThat(identities.findSubject(userId, "google")).isEqualTo(subject)
    }

    @Test
    fun `an identity keeps the date it was linked`() {
        identities.insert(newUser(), "google", subject)

        // Both dates come from the database clock.
        val age = jdbcTemplate.queryForObject(
            "SELECT TIMESTAMPDIFF(SECOND, CREATED_AT, NOW()) FROM USER_IDENTITY WHERE SUBJECT = ?",
            Long::class.javaObjectType, subject
        )
        assertThat(age).isBetween(0L, 60L)
    }

    @Test
    fun `an unknown identity gives null`() {
        assertThat(identities.findUserId("google", subject)).isNull()
        assertThat(identities.findSubject(newUser(), "google")).isNull()
    }

    @Test
    fun `subjects that differ only in case are different`() {
        val upper = newUser()
        val lower = newUser()

        identities.insert(upper, "google", subject)
        identities.insert(lower, "google", subject.lowercase())

        assertThat(identities.findUserId("google", subject)).isEqualTo(upper)
        assertThat(identities.findUserId("google", subject.lowercase())).isEqualTo(lower)
    }

    @Test
    fun `an identity belongs to one user only`() {
        identities.insert(newUser(), "google", subject)

        assertThrows<DuplicateKeyException> { identities.insert(newUser(), "google", subject) }
    }

    @Test
    fun `a user has one identity per provider`() {
        val userId = newUser()
        identities.insert(userId, "google", subject)

        assertThrows<DuplicateKeyException> { identities.insert(userId, "google", "other-$subject") }
    }

    @Test
    fun `deleting the user deletes the identity`() {
        val userId = newUser()
        identities.insert(userId, "google", subject)

        jdbcTemplate.update("DELETE FROM USER WHERE ID = ?", userId)

        assertThat(identities.findUserId("google", subject)).isNull()
    }

    private fun newUser(): Long {
        val name = "user-" + UUID.randomUUID().toString().take(12)
        return userRepository.insertUser(
            User(name, "Test", "User", "$name@example.com", null, password = null, modifiedDate = null, socialLogin = true)
        )
    }
}
