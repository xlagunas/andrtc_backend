package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Runs on the database, so that its own collation decides which usernames are the same. */
@SpringBootTest
@Transactional
class UsernameProposerTest {

    @Autowired
    private lateinit var userRepository: UserRepository

    private val proposer by lazy { UsernameProposer(userRepository) }
    private val s = UUID.randomUUID().toString().replace("-", "").take(8)

    @Test
    fun `the email local part without its tag`() {
        assertThat(proposer.propose("Anna.Puig$s+viv@x.com", null, null)).isEqualTo("anna.puig$s")
    }

    @Test
    fun `accents are removed`() {
        assertThat(proposer.propose("Núria$s@x.com", null, null)).isEqualTo("nuria$s")
    }

    @Test
    fun `a very short local part gives way to the names`() {
        assertThat(proposer.propose("a@x.com", "Anna", "Puig$s")).isEqualTo("annapuig$s")
    }

    @Test
    fun `with nothing to use it starts from user`() {
        assertThat(proposer.propose("a@x.com", null, null)).matches("user\\d*")
    }

    @Test
    fun `an underscore is not a wildcard`() {
        existing("anxna$s")

        assertThat(proposer.propose("an_na$s@x.com", null, null)).isEqualTo("an_na$s")
    }

    @Test
    fun `a username taken in another case gets a number`() {
        existing("Anna$s")

        assertThat(proposer.propose("anna$s@x.com", null, null)).matches("anna$s\\d{3}")
    }

    @Test
    fun `a username taken with an accent gets a number`() {
        existing("ànna$s")

        assertThat(proposer.propose("anna$s@x.com", null, null)).matches("anna$s\\d{3}")
    }

    @Test
    fun `a long name is cut to 30 characters`() {
        assertThat(proposer.propose("a".repeat(300), null, null)).isEqualTo("a".repeat(30))
    }

    @Test
    fun `when everything is taken it gives up after 7 tries`() {
        val everythingTaken = mock(UserRepository::class.java) { true }

        assertThat(UsernameProposer(everythingTaken).propose("anna@x.com", null, null)).isNull()
        verify(everythingTaken, times(7)).usernameExists(anyString())
    }

    private fun existing(username: String) {
        userRepository.insertUser(
            User(username, "Test", "User", "$username-$s@example.com", null, password = null, modifiedDate = null, socialLogin = true)
        )
    }
}
