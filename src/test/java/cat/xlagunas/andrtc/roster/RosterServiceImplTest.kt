package cat.xlagunas.andrtc.roster

import cat.xlagunas.andrtc.user.ExistingUserException
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserTestBuilder
import org.hamcrest.Matchers.empty
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.hasSize
import org.hamcrest.Matchers.not
import org.junit.Assert.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.annotation.Rollback
import org.springframework.test.context.junit4.SpringRunner
import org.springframework.transaction.annotation.Transactional

@RunWith(SpringRunner::class)
@SpringBootTest
class RosterServiceImplTest {

    @Autowired
    lateinit var template: JdbcTemplate

    @Autowired
    lateinit var rosterRepository: RosterRepository

    @Autowired
    lateinit var userRepository: UserRepository

    private lateinit var rosterService: RosterService
    private var ownerId: Long = 0
    private var userId: Long = 0

    @Before
    @Throws(ExistingUserException::class)
    fun setUp() {
        ownerId = userRepository.insertUser(UserTestBuilder.user)
        userId = userRepository.insertUser(UserTestBuilder.user)

        rosterService = RosterServiceImpl(rosterRepository)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingUserException::class, ExistingRelationshipException::class)
    fun givenUserHasFriends_whenGetAllFriends_thenReturnAll() {
        for (i in 0 until TOTAL_FRIENDS) {
            val userId = userRepository.insertUser(UserTestBuilder.getUser(0, "aPass$i", "aPic"))
            rosterService.requestFriendship(ownerId, userId)
        }

        assertThat(rosterService.getAllFriends(ownerId), hasSize(TOTAL_FRIENDS))
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingUserException::class, ExistingRelationshipException::class)
    fun whenFilterByRelationship_thenReturnOnlyMatchingRelationship() {
        for (i in 0 until TOTAL_FRIENDS_TO_FILTER) {
            val userId = userRepository.insertUser(UserTestBuilder.getUser(0, "aPass$i", "aPic"))
            rosterService.requestFriendship(ownerId, userId)
            if (i % 2 == 0) {
                rosterService.acceptFriendship(ownerId, userId)
            }
        }

        assertThat(rosterService.filterFriendsByStatus(ownerId, FriendshipStatus.ACCEPTED), hasSize(TOTAL_FRIENDS_TO_FILTER / 2))
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class)
    fun whenAcceptFriendship_thenRelationshipUpdated() {
        rosterService.requestFriendship(ownerId, userId)

        rosterService.acceptFriendship(ownerId, userId)

        assertThat(rosterService.filterFriendsByStatus(ownerId, FriendshipStatus.ACCEPTED), hasSize(1))
        assertThat(rosterService.filterFriendsByStatus(userId, FriendshipStatus.ACCEPTED), hasSize(1))
    }

    @Test
    @Transactional
    @Rollback
    fun whenRequestFriendship_thenBothRelationshipsCreated() {
        rosterService.requestFriendship(ownerId, userId)

        assertThat(rosterService.getAllFriends(ownerId), hasSize(1))
        assertThat(rosterService.getAllFriends(userId), hasSize(1))

        assertThat(rosterService.getAllFriends(ownerId)[0].status, equalTo(FriendshipStatus.REQUESTED))
        assertThat(rosterService.getAllFriends(userId)[0].status, equalTo(FriendshipStatus.PENDING))
    }

    @Test
    @Transactional
    @Rollback
    fun whenRejectFriendship_thenBothRelationshipsRemoved() {
        rosterService.requestFriendship(ownerId, userId)

        rosterService.rejectFriendship(ownerId, userId)

        assertThat(rosterService.getAllFriends(ownerId), empty())
        assertThat(rosterService.getAllFriends(userId), empty())
    }

    @Test
    @Transactional
    @Rollback
    fun whenUpdatedRelationship_thenStatusChanged() {
        rosterService.requestFriendship(ownerId, userId)
        rosterService.acceptFriendship(ownerId, userId)

        val rels = rosterService.getAllFriendshipIds(ownerId)
        assertThat(rels, not(empty()))
        rosterService.updateFriendshipStatus(rels[0], FriendshipStatus.BLOCKED)

        assertThat(rosterService.filterFriendsByStatus(ownerId, FriendshipStatus.BLOCKED), hasSize(1))
    }

    companion object {
        private const val TOTAL_FRIENDS = 100
        private const val TOTAL_FRIENDS_TO_FILTER = 10
    }
}
