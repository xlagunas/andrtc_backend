package cat.xlagunas.andrtc.roster

interface RosterRepository {

    @Throws(ExistingRelationshipException::class)
    fun insertRoster(roster: Roster): Long

    fun updateRelationship(relationshipId: Long, status: String): Boolean

    fun findRosterRelationship(relationshipId: Long): Roster

    fun findAll(userId: Long): List<JoinedRoster>

    fun findAllIds(userId: Long): List<Long>

    fun findByStatus(userId: Long, status: String): List<JoinedRoster>

    fun findBothRelationships(userId: Long, contactId: Long): List<Long>

    fun removeRelationships(ids: List<Long>): Boolean

    fun findByUsernameOrName(ownerId: Long, query: String): List<JoinedRoster>
}
