package cat.xlagunas.andrtc.roster

interface RosterService {

    fun getAllFriends(id: Long): List<FriendDto>

    fun filterFriendsByStatus(id: Long, status: FriendshipStatus): List<FriendDto>

    fun getAllFriendshipIds(userId: Long): List<Long>

    fun acceptFriendship(userId: Long, ownerId: Long)

    @Throws(ExistingRelationshipException::class)
    fun requestFriendship(userId: Long, contactId: Long)

    fun rejectFriendship(userId: Long, contactId: Long)

    fun updateFriendshipStatus(friendshipId: Long, status: FriendshipStatus)

    fun search(userId: Long, query: String): List<JoinedRoster>
}
