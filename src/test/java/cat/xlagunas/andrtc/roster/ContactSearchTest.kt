package cat.xlagunas.andrtc.roster

import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional

/** Runs against the shared test database, so the fixtures use names no other test creates. */
@SpringBootTest
@Transactional
class ContactSearchTest {

    @Autowired
    lateinit var rosterRepository: RosterRepository

    @Autowired
    lateinit var userRepository: UserRepository

    private var searcherId = 0L
    private var annaId = 0L

    @BeforeEach
    fun createUsers() {
        searcherId = insertUser("zsearcher", "Zsearch", "Zowner")
        annaId = insertUser("zwanna_99", "Zanna Maria", "Zpuig Zserra")
        insertUser("zwother", "Zother", "Zperson")
    }

    @Test
    fun `finds a user by part of the username`() = assertFindsOnlyAnna("wanna")

    @Test
    fun `finds a user by first name`() = assertFindsOnlyAnna("Zanna")

    @Test
    fun `finds a user by last name`() = assertFindsOnlyAnna("Zpuig")

    @Test
    fun `ignores case`() = assertFindsOnlyAnna("zANNA zPUIG")

    @Test
    fun `finds a user when a middle name is left out`() = assertFindsOnlyAnna("Zanna Zpuig")

    @Test
    fun `finds a user by last name followed by first name`() = assertFindsOnlyAnna("Zpuig Zanna")

    @Test
    fun `finds a user by username combined with last name`() = assertFindsOnlyAnna("zwanna_99 Zserra")

    @Test
    fun `ignores extra whitespace`() = assertFindsOnlyAnna("  Zanna   Zpuig ")

    @Test
    fun `requires every word to match`() {
        assertThat(search("Zanna Zperson")).isEmpty()
    }

    @Test
    fun `finds a user by the full email`() = assertFindsOnlyAnna("zwanna_99@mail.test")

    @Test
    fun `ignores case and surrounding whitespace in the email`() = assertFindsOnlyAnna(" ZWanna_99@Mail.test ")

    @Test
    fun `does not find users by part of the email`() {
        assertThat(search("@mail.test")).isEmpty()
        assertThat(search("zwanna_99@mail")).isEmpty()
    }

    @Test
    fun `does not use wildcards in the email`() {
        assertThat(search("%@mail.test")).isEmpty()
        assertThat(search("zwanna_9_@mail.test")).isEmpty()
    }

    @Test
    fun `leaves out the searcher when searching by email`() {
        assertThat(search("zsearcher@mail.test")).isEmpty()
    }

    @Test
    fun `treats an underscore as plain text`() = assertFindsOnlyAnna("zwanna_")

    @Test
    fun `does not use an underscore as a wildcard`() {
        assertThat(search("zwann_")).isEmpty()
    }

    @Test
    fun `does not use a percent sign as a wildcard`() {
        assertThat(search("zw%99")).isEmpty()
    }

    @Test
    fun `finds text containing the escape character`() {
        val id = insertUser("zbang!user", "Zbang", "Zmark")

        assertThat(search("zbang!u")).containsExactly(id)
    }

    @Test
    fun `returns nothing for a blank search`() {
        assertThat(search("   ")).isEmpty()
    }

    @Test
    fun `leaves out the searcher`() {
        assertThat(search("zsearcher")).isEmpty()
    }

    @Test
    fun `leaves out existing contacts`() {
        rosterRepository.insertRoster(
            Roster(owner = searcherId, contact = annaId, relationStatus = FriendshipStatus.ACCEPTED.name)
        )

        assertThat(search("Zanna")).isEmpty()
    }

    private fun assertFindsOnlyAnna(query: String) {
        assertThat(search(query)).containsExactly(annaId)
    }

    private fun search(query: String): List<Long> =
        rosterRepository.findByUsernameOrName(searcherId, query).map { it.id }

    private fun insertUser(username: String, firstname: String, lastname: String): Long =
        userRepository.insertUser(
            User(
                username = username,
                firstname = firstname,
                lastname = lastname,
                email = "$username@mail.test",
                profilePic = null,
                password = "aPass",
                modifiedDate = null
            )
        )
}
