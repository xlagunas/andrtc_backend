package cat.xlagunas.andrtc.roster

import org.springframework.transaction.annotation.Transactional

open class RosterServiceImpl(
    private val rosterRepository: RosterRepository
) : RosterService {

    override fun getAllFriends(id: Long): List<FriendDto> =
        rosterRepository.findAll(id).map(RosterConverter::convert)

    override fun filterFriendsByStatus(id: Long, status: FriendshipStatus): List<FriendDto> =
        rosterRepository.findByStatus(id, status.name).map(RosterConverter::convert)

    override fun getAllFriendshipIds(userId: Long): List<Long> =
        rosterRepository.findAllIds(userId)

    @Transactional
    override fun acceptFriendship(userId: Long, ownerId: Long) {
        val relationships = rosterRepository.findBothRelationships(userId, ownerId)
            .map(rosterRepository::findRosterRelationship)

        // PENDING is the side that received the request; the sender's own side is REQUESTED.
        when (relationships.find { it.owner == userId }?.relationStatus) {
            FriendshipStatus.ACCEPTED.name -> return
            FriendshipStatus.PENDING.name -> Unit
            else -> throw FriendshipRequestNotFoundException()
        }

        relationships
            .map(RosterHelper::acceptFriendship)
            .forEach { roster -> rosterRepository.updateRelationship(roster.id, roster.relationStatus!!) }
    }

    @Transactional(rollbackFor = [ExistingRelationshipException::class])
    @Throws(ExistingRelationshipException::class)
    override fun requestFriendship(userId: Long, contactId: Long) {
        val friendships = listOf(
            RosterHelper.createRequestFriendship(userId, contactId),
            RosterHelper.createPendingFriendship(contactId, userId)
        )

        for (roster in friendships) {
            rosterRepository.insertRoster(roster)
        }
    }

    override fun rejectFriendship(userId: Long, contactId: Long) {
        val relationshipsId = rosterRepository.findBothRelationships(userId, contactId)
        rosterRepository.removeRelationships(relationshipsId)
    }

    override fun search(userId: Long, query: String): List<JoinedRoster> =
        rosterRepository.findByUsernameOrName(userId, query)
}
