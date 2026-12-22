package cat.xlagunas.andrtc.roster

import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder

class RosterRepositoryImpl(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
    private val rowMapper: RosterRowMapper
) : RosterRepository {

    @Throws(ExistingRelationshipException::class)
    override fun insertRoster(roster: Roster): Long {
        try {
            val holder = GeneratedKeyHolder()
            jdbcTemplate.update(
                INSERT_RELATIONSHIP,
                RosterNamedParameter.insertRosterNamedParameter(roster),
                holder
            )
            return holder.key!!.toLong()
        } catch (ex: DuplicateKeyException) {
            throw ExistingRelationshipException(ex)
        }
    }

    override fun updateRelationship(relationshipId: Long, status: String): Boolean {
        val affectedRows = jdbcTemplate.update(
            UPDATE_RELATIONSHIP,
            RosterNamedParameter.updateRosterNamedParameter(relationshipId, status)
        )
        return affectedRows > 0
    }

    override fun findRosterRelationship(relationshipId: Long): Roster =
        jdbcTemplate.queryForObject(
            FIND_FRIENDSHIP,
            RosterNamedParameter.findRoster(relationshipId),
            rowMapper.getRoster()
        )!!

    override fun findAll(userId: Long): List<JoinedRoster> =
        jdbcTemplate.query(FIND_FRIENDSHIPS, RosterNamedParameter.findAll(userId), rowMapper.findAllRosterMapper())

    override fun findAllIds(userId: Long): List<Long> =
        jdbcTemplate.query(FIND_FRIENDSHIP_ID_ONLY, RosterNamedParameter.findAllIdOnly(userId), rowMapper.getRelationshipIds())

    override fun findByStatus(userId: Long, status: String): List<JoinedRoster> =
        jdbcTemplate.query(FIND_FILTERED_FRIENDSHIPS, RosterNamedParameter.findByStatus(userId, status), rowMapper.findAllRosterMapper())

    override fun findBothRelationships(userId: Long, contactId: Long): List<Long> =
        jdbcTemplate.query(FIND_PAIR_FRIENDSHIP_IDS, RosterNamedParameter.findPair(userId, contactId), rowMapper.getRelationshipIds())

    override fun removeRelationships(ids: List<Long>): Boolean {
        val updatedRows = jdbcTemplate.update(REMOVE_FRIENDSHIP_BY_ID, RosterNamedParameter.deleteById(ids))
        return updatedRows == 2
    }

    /**
     * Every word of the query has to appear in the username, the first name or the last name, in any order.
     * Emails only match in full: a partial match on a common domain would return most of the users.
     */
    override fun findByUsernameOrName(ownerId: Long, query: String): List<JoinedRoster> {
        val words = query.split(WHITESPACE).filter { it.isNotEmpty() }
        if (words.isEmpty()) {
            return emptyList()
        }

        val params = MapSqlParameterSource("owner", ownerId)
            .addValue("email", query.trim())
        words.forEachIndexed { index, word -> params.addValue("word$index", "%${escapeLike(word)}%") }
        val wordConditions = words.indices.joinToString(" AND ") { index ->
            "CONCAT_WS(' ', USERNAME, FIRST_NAME, LAST_NAME) LIKE :word$index ESCAPE '!'"
        }
        return jdbcTemplate.query("$FIND_CONTACTS AND (EMAIL = :email OR ($wordConditions))", params, rowMapper.searchContact())
    }

    private fun escapeLike(text: String): String = text.replace(LIKE_SPECIAL_CHARACTERS) { "!${it.value}" }

    companion object {
        private val WHITESPACE = Regex("\\s+")
        private val LIKE_SPECIAL_CHARACTERS = Regex("[!%_]")

        /**
         * The picture of the user aliased as `u`, only if that user is a friend of `:owner`; null otherwise.
         * It looks at the row owned by the user in the picture, because it is their consent that counts.
         */
        const val VISIBLE_PROFILE_PIC =
            "CASE WHEN EXISTS (SELECT 1 FROM ROSTER f WHERE f.OWNER = u.ID AND f.CONTACT = :owner " +
                "AND f.STATUS = 'ACCEPTED') THEN u.PROFILE_PIC END AS PROFILE_PIC"

        private const val INSERT_RELATIONSHIP =
            "INSERT INTO ROSTER (OWNER, CONTACT, STATUS) VALUES (:owner, :contact, :status)"

        private const val UPDATE_RELATIONSHIP =
            "UPDATE ROSTER SET STATUS = :status WHERE ROSTER.ID = :id"

        private const val FIND_FRIENDSHIPS =
            "SELECT u.ID, USERNAME, CONCAT_WS(' ', FIRST_NAME, LAST_NAME) AS NAME, $VISIBLE_PROFILE_PIC, STATUS FROM ROSTER " +
                "LEFT JOIN USER u ON ROSTER.CONTACT = u.ID WHERE OWNER = :owner"

        private const val FIND_FILTERED_FRIENDSHIPS =
            "SELECT u.ID, USERNAME, CONCAT_WS(' ', FIRST_NAME, LAST_NAME) AS NAME, $VISIBLE_PROFILE_PIC, STATUS FROM ROSTER " +
                "LEFT JOIN USER u ON ROSTER.CONTACT = u.ID WHERE OWNER = :owner AND STATUS = :status"

        private const val FIND_FRIENDSHIP =
            "SELECT * FROM ROSTER WHERE ROSTER.ID = :id"

        private const val FIND_PAIR_FRIENDSHIP_IDS =
            "SELECT ID FROM ROSTER WHERE (ROSTER.CONTACT = :contact AND ROSTER.OWNER = :owner) OR (ROSTER.CONTACT = :owner AND ROSTER.OWNER = :contact)"

        private const val REMOVE_FRIENDSHIP_BY_ID =
            "DELETE FROM ROSTER WHERE ROSTER.ID IN (:idList)"

        private const val FIND_FRIENDSHIP_ID_ONLY =
            "SELECT ID FROM ROSTER WHERE ROSTER.OWNER = :owner"

        private const val FIND_CONTACTS =
            "SELECT u.ID, CONCAT_WS(' ',FIRST_NAME,LAST_NAME) AS NAME, NULL AS PROFILE_PIC, 'NONE' AS STATUS, USERNAME FROM USER u " +
                "WHERE ID NOT IN (SELECT ROSTER.CONTACT FROM ROSTER WHERE OWNER = :owner) AND ID <> :owner"
    }
}
