package cat.xlagunas.andrtc.roster

import org.springframework.jdbc.core.RowMapper

class RosterRowMapper {

    fun findAllRosterMapper(): RowMapper<JoinedRoster> = RowMapper { rs, _ ->
        JoinedRoster(
            id = rs.getLong(rs.findColumn("ID")),
            email = rs.getString(rs.findColumn("EMAIL")),
            username = rs.getString(rs.findColumn("USERNAME")),
            name = rs.getString(rs.findColumn("NAME")),
            profilePic = rs.getString(rs.findColumn("PROFILE_PIC")),
            status = rs.getString(rs.findColumn("STATUS"))
        )
    }

    fun searchContact(): RowMapper<JoinedRoster> = RowMapper { rs, _ ->
        JoinedRoster(
            id = rs.getLong(rs.findColumn("ID")),
            email = rs.getString(rs.findColumn("EMAIL")),
            username = rs.getString(rs.findColumn("USERNAME")),
            name = rs.getString(rs.findColumn("NAME")),
            profilePic = rs.getString(rs.findColumn("PROFILE_PIC")),
            status = rs.getString(rs.findColumn("STATUS"))
        )
    }

    fun getRoster(): RowMapper<Roster> = RowMapper { rs, _ ->
        Roster(
            id = rs.getLong(rs.findColumn("ID")),
            owner = rs.getLong(rs.findColumn("OWNER")),
            contact = rs.getLong(rs.findColumn("CONTACT")),
            relationStatus = rs.getString(rs.findColumn("STATUS"))
        )
    }

    fun getRelationshipIds(): RowMapper<Long> = RowMapper { rs, _ ->
        rs.getLong(rs.findColumn("ID"))
    }
}
