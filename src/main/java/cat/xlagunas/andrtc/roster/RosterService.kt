package cat.xlagunas.andrtc.roster

interface RosterService {

    fun getAllFriends(id: Long): List<FriendDto>

    fun filterFriendsByStatus(id: Long, status: FriendshipStatus): List<FriendDto>

    fun getAllFriendshipIds(userId: Long): List<Long>

    /** Accepts the request that [ownerId] sent to [userId]. Does nothing if they are already friends. */
    @Throws(FriendshipRequestNotFoundException::class)
    fun acceptFriendship(userId: Long, ownerId: Long)

    @Throws(ExistingRelationshipException::class)
    fun requestFriendship(userId: Long, contactId: Long)

    fun rejectFriendship(userId: Long, contactId: Long)

    fun search(userId: Long, query: String): List<JoinedRoster>
}
