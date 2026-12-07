package cat.xlagunas.andrtc.roster

object RosterHelper {
    fun updateRelationship(roster: Roster, relationStatus: String): Roster =
        roster.copy(relationStatus = relationStatus)

    fun createRequestFriendship(ownerId: Long, contactId: Long): Roster =
        Roster(owner = ownerId, contact = contactId, relationStatus = FriendshipStatus.REQUESTED.name)

    fun createPendingFriendship(ownerId: Long, contactId: Long): Roster =
        Roster(owner = ownerId, contact = contactId, relationStatus = FriendshipStatus.PENDING.name)

    fun acceptFriendship(roster: Roster): Roster =
        updateRelationship(roster, FriendshipStatus.ACCEPTED.name)
}
