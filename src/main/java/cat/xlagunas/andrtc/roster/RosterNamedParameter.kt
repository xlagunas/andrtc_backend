package cat.xlagunas.andrtc.roster

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource

object RosterNamedParameter {

    fun insertRosterNamedParameter(roster: Roster): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("contact", roster.contact)
            .addValue("owner", roster.owner)
            .addValue("status", roster.relationStatus)

    fun updateRosterNamedParameter(relationshipId: Long, status: String): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("id", relationshipId)
            .addValue("status", status)

    fun findByStatus(userId: Long, status: String): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("status", status)
            .addValue("owner", userId)

    fun findPair(userId: Long, contactId: Long): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("owner", userId)
            .addValue("contact", contactId)

    fun findRoster(relationshipId: Long): MapSqlParameterSource =
        MapSqlParameterSource("id", relationshipId)

    fun findAll(userId: Long): MapSqlParameterSource =
        MapSqlParameterSource("owner", userId)

    fun deleteById(ids: List<Long>): MapSqlParameterSource =
        MapSqlParameterSource("idList", ids)

    fun findAllIdOnly(userId: Long): MapSqlParameterSource =
        MapSqlParameterSource("owner", userId)
}
