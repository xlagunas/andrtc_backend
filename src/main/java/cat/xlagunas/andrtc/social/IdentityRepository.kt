package cat.xlagunas.andrtc.social

import org.springframework.jdbc.core.JdbcTemplate

/** The outside accounts linked to each user. */
class IdentityRepository(private val jdbcTemplate: JdbcTemplate) {

    fun findUserId(provider: String, subject: String): Long? =
        jdbcTemplate.queryForList(FIND_USER_ID, Long::class.javaObjectType, provider, subject).firstOrNull()

    fun findSubject(userId: Long, provider: String): String? =
        jdbcTemplate.queryForList(FIND_SUBJECT, String::class.java, userId, provider).firstOrNull()

    /** Throws DuplicateKeyException when the identity is taken, or the user already has one of that provider. */
    fun insert(userId: Long, provider: String, subject: String) {
        jdbcTemplate.update(INSERT, userId, provider, subject)
    }

    private companion object {
        const val FIND_USER_ID = "SELECT USER_ID FROM USER_IDENTITY WHERE PROVIDER = ? AND SUBJECT = ?"
        const val FIND_SUBJECT = "SELECT SUBJECT FROM USER_IDENTITY WHERE USER_ID = ? AND PROVIDER = ?"
        const val INSERT = "INSERT INTO USER_IDENTITY (USER_ID, PROVIDER, SUBJECT) VALUES (?, ?, ?)"
    }
}
