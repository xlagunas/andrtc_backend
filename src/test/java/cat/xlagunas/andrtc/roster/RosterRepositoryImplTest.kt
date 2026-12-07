package cat.xlagunas.andrtc.roster

import cat.xlagunas.andrtc.user.ExistingUserException
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserTestBuilder
import org.assertj.core.api.Assertions.assertThat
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
class RosterRepositoryImplTest {

    @Autowired
    lateinit var rosterRepositoryImpl: RosterRepository

    @Autowired
    lateinit var userRepositoryImpl: UserRepository

    @Autowired
    lateinit var template: JdbcTemplate

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class, ExistingUserException::class)
    fun whenInsert_thenRosterPersisted() {
        val userId = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(10))
        val contactId = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(20))
        val roster = Roster(contact = contactId, owner = userId, relationStatus = FriendshipStatus.ACCEPTED.name)

        val id = rosterRepositoryImpl.insertRoster(roster)

        assert(id > 0)
    }

    @Test(expected = ExistingRelationshipException::class)
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class, ExistingUserException::class)
    fun givenExistingRelationship_whenInsert_thenErrorInserting() {
        val idUser1 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(1))
        val idUser2 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(2))
        val roster = Roster(contact = idUser2, owner = idUser1, relationStatus = FriendshipStatus.ACCEPTED.name)
        rosterRepositoryImpl.insertRoster(roster)

        rosterRepositoryImpl.insertRoster(
            Roster(contact = idUser2, owner = idUser1, relationStatus = FriendshipStatus.REJECTED.name)
        )
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class, ExistingUserException::class)
    fun givenExistingRelationship_whenUpdateStatus_thenSuccess() {
        val idUser1 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(1))
        val idUser2 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(2))
        val id = rosterRepositoryImpl.insertRoster(
            Roster(contact = idUser2, owner = idUser1, relationStatus = FriendshipStatus.ACCEPTED.name)
        )

        rosterRepositoryImpl.updateRelationship(id, FriendshipStatus.REJECTED.name)

        val friend = rosterRepositoryImpl.findAll(idUser1)
        assertThat(friend).hasSize(1)
        assertThat(friend[0].status).isEqualTo(FriendshipStatus.REJECTED.name)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class, ExistingUserException::class)
    fun givenUserWithRelationships_whenGetAll_thenAllReturned() {
        val idUser1 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(1))
        for (i in 2..5) {
            val idContact = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(i))
            rosterRepositoryImpl.insertRoster(
                Roster(owner = idUser1, contact = idContact, relationStatus = FriendshipStatus.ACCEPTED.name)
            )
        }

        val friendDtoList = rosterRepositoryImpl.findAll(idUser1)

        assertThat(friendDtoList).hasSize(4)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingRelationshipException::class, ExistingUserException::class)
    fun givenUserWithRelationships_whenGetByRelationship_thenReturnFilteredValues() {
        val idUser1 = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(1))
        for (i in 2..6) {
            val idUser = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(i))
            rosterRepositoryImpl.insertRoster(
                Roster(
                    owner = idUser1,
                    contact = idUser,
                    relationStatus = if (i % 2 == 0) FriendshipStatus.ACCEPTED.name else FriendshipStatus.PENDING.name
                )
            )
        }

        val pendingList = rosterRepositoryImpl.findByStatus(idUser1, FriendshipStatus.PENDING.name)
        val acceptedList = rosterRepositoryImpl.findByStatus(idUser1, FriendshipStatus.ACCEPTED.name)
        val allList = rosterRepositoryImpl.findAll(idUser1)

        assertThat(pendingList).hasSize(2)
        assertThat(acceptedList).hasSize(3)
        assertThat(allList).hasSize(5)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingUserException::class, ExistingRelationshipException::class)
    fun givenExistingRelationship_whenQueryById_thenReturnRoster() {
        val expected = insertAndReturnOne()

        val roster = rosterRepositoryImpl.findRosterRelationship(expected.id)

        assertThat(expected).isEqualToComparingFieldByField(roster)
    }

    @Throws(ExistingUserException::class, ExistingRelationshipException::class)
    private fun insertAndReturnOne(): Roster {
        val userId = userRepositoryImpl.insertUser(UserTestBuilder.user)
        val contactId = userRepositoryImpl.insertUser(UserTestBuilder.user)

        val id = rosterRepositoryImpl.insertRoster(
            Roster(owner = userId, contact = contactId, relationStatus = FriendshipStatus.ACCEPTED.name)
        )

        return Roster(
            id = id,
            contact = contactId,
            owner = userId,
            relationStatus = FriendshipStatus.ACCEPTED.name
        )
    }
}
