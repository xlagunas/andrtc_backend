package cat.xlagunas.andrtc.call

import cat.xlagunas.andrtc.roster.JoinedRoster
import org.springframework.jdbc.core.RowMapper

class ConferenceRowMapper {

    fun findAllRosterMapper(): RowMapper<Conference> = RowMapper { rs, _ ->
        Conference(
            rs.getString(rs.findColumn("ID")),
            rs.getDate(rs.findColumn("DATE"))
        )
    }

    fun findAllAttendees(): RowMapper<JoinedConferenceAttendee> = RowMapper { rs, _ ->
        JoinedConferenceAttendee(
            isStarter = rs.getBoolean(rs.findColumn("STARTER")),
            roster = JoinedRoster.Builder()
                .id(rs.getLong(rs.findColumn("ID")))
                .email(rs.getString(rs.findColumn("EMAIL")))
                .username(rs.getString(rs.findColumn("USERNAME")))
                .name(rs.getString(rs.findColumn("USERNAME")))
                .profilePic(rs.getString(rs.findColumn("PROFILE_PIC")))
                .build()
        )
    }
}
