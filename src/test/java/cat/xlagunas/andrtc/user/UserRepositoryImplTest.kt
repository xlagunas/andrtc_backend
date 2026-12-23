package cat.xlagunas.andrtc.user

import cat.xlagunas.andrtc.common.UserRowMapper

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.NoOpPasswordEncoder
import org.springframework.test.annotation.Rollback
import org.springframework.transaction.annotation.Transactional

import java.time.Instant
import java.util.Optional

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

@SpringBootTest
class UserRepositoryImplTest {

    @Autowired
    internal var template: JdbcTemplate? = null

    private lateinit var userRepository: UserRepository

    private lateinit var user: User

    @BeforeEach
    fun setUp() {
        user = UserTestBuilder.user
        userRepository = UserRepositoryImpl(template!!, UserRowMapper(), NoOpPasswordEncoder.getInstance())
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingUserException::class)
    fun whenInsert_thenUserPersisted() {
        val id = userRepository.insertUser(user)

        val User = userRepository.findUserOptional(id)
        assertThat(User.isPresent)
        assertThat(User.get()).isEqualToIgnoringGivenFields(user, "id", "modifiedDate")
    }

    @Test
    @Rollback
    @Transactional
    @Throws(ExistingUserException::class)
    fun givenUsernameAlreadyUsed_whenInsertingUser_thenThrowException() {
        userRepository.insertUser(user)
        assertThrows<ExistingUserException> { userRepository.insertUser(user) }
    }

    @Test
    @Rollback
    @Transactional
    @Throws(ExistingUserException::class)
    fun givenValidUser_whenUpdatePassword_thenUserUpdated() {
        val id = userRepository.insertUser(user)

        val state = userRepository.updatePassword(id, "newPass")

        assertTrue(state)
    }

    @Test
    @Rollback
    @Transactional
    fun givenNonValidUser_whenUpdatePassword_thenFailed() {
        val state = userRepository.updatePassword(-1, "newPass")

        assertFalse(state)
    }

    @Test
    @Rollback
    @Transactional
    @Throws(ExistingUserException::class)
    fun whenUpdateProfilePic_thenUserUpdated() {
        val id = userRepository.insertUser(user)

        val state = userRepository
                .updateProfilePic(id, "https://google.com/aPic1")

        assertTrue(state)
    }

    @Test
    @Rollback
    @Transactional
    fun `a user with social login can have no password`() {
        val id = userRepository.insertUser(user.copy(password = null, socialLogin = true))

        assertThat(userRepository.findUser(id).password).isNull()
        assertThat(userRepository.findUser(id).socialLogin).isTrue()
    }

    @Test
    @Rollback
    @Transactional
    fun `the database refuses a user with neither password nor social login`() {
        assertThrows<DataIntegrityViolationException> { userRepository.insertUser(user.copy(password = null)) }

        val id = userRepository.insertUser(user)
        listOf(null, "").forEach { password ->
            assertThrows<DataIntegrityViolationException> {
                template!!.update("UPDATE USER SET PASSWORD = ? WHERE ID = ?", password, id)
            }
        }
    }

    @Test
    @Rollback
    @Transactional
    fun `the password date has no fraction of a second`() {
        val id = userRepository.insertUser(user)

        val date = userRepository.findUser(id).modifiedDate!!

        assertThat(date.nano).isZero()
        assertThat(date).isBeforeOrEqualTo(Instant.now())
    }
}
