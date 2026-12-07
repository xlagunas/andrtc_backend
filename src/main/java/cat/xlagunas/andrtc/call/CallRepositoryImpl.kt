package cat.xlagunas.andrtc.call

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import java.sql.Date
import java.time.Instant
import java.util.UUID

class CallRepositoryImpl(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
    private val rowMapper: ConferenceRowMapper
) : CallRepository {

    override fun createCall(): Conference {
        val conference = Conference(UUID.randomUUID().toString(), Date.from(Instant.now()))

        jdbcTemplate.update(
            CREATE_CONFERENCE,
            MapSqlParameterSource("callId", conference.callId)
                .addValue("date", conference.date)
        )
        return conference
    }

    override fun updateCallContact(callId: String, userId: Long, isStarter: Boolean, status: CallRepository.Status) {
        jdbcTemplate.update(
            JOIN_USER,
            MapSqlParameterSource()
                .addValue("callId", callId)
                .addValue("userId", userId)
                .addValue("isStarter", isStarter)
                .addValue("status", CallRepository.Status.ACCEPTED.name)
        )
    }

    override fun addCallContacts(callId: String, userIds: List<Long>, isStarter: Boolean, status: CallRepository.Status) {
        if (userIds.isEmpty()) return
        val batch = userIds.map {
            MapSqlParameterSource()
                .addValue("callId", callId)
                .addValue("userId", it)
                .addValue("isStarter", isStarter)
                .addValue("status", status.name)
        }.toTypedArray()
        jdbcTemplate.batchUpdate(JOIN_USER, batch)
    }

    override fun getConferenceById(callId: String): Conference =
        jdbcTemplate.queryForObject(
            FIND_CONFERENCE,
            MapSqlParameterSource("callId", callId),
            rowMapper.findAllRosterMapper()
        )!!

    override fun getAttendees(callId: String, userId: Long): List<JoinedConferenceAttendee> =
        jdbcTemplate.query(
            GET_CONFERENCE_USERS,
            MapSqlParameterSource()
                .addValue("callId", callId)
                .addValue("userId", userId),
            rowMapper.findAllAttendees()
        )

    companion object {
        private const val CREATE_CONFERENCE = "INSERT INTO CONFERENCE (ID, DATE) VALUES (:callId, :date)"
        private const val FIND_CONFERENCE = "SELECT * FROM CONFERENCE WHERE ID = :callId"
        private const val JOIN_USER =
            "INSERT INTO CONFERENCE_ATTENDEE (CONFERENCE, PARTICIPANT, STARTER, STATUS) " +
                "VALUES (:callId, :userId, :isStarter, :status)"
        private const val GET_CONFERENCE_USERS =
            "SELECT u.ID, EMAIL, USERNAME, CONCAT_WS(' ', FIRST_NAME, LAST_NAME) AS NAME, " +
                "PROFILE_PIC, CONFERENCE_ATTENDEE.STARTER FROM CONFERENCE_ATTENDEE LEFT JOIN USER u ON u.ID = CONFERENCE_ATTENDEE.PARTICIPANT " +
                "WHERE CONFERENCE = :callId AND NOT CONFERENCE_ATTENDEE.PARTICIPANT=:userId"
    }
}
