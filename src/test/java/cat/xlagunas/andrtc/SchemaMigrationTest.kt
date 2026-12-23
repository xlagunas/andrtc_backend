package cat.xlagunas.andrtc

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.core.env.Environment
import org.springframework.core.io.ClassPathResource
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator

/** The production database already exists: the schema script has to bring the old tables up to date. */
@SpringBootTest
class SchemaMigrationTest {

    @Autowired
    private lateinit var environment: Environment

    @Test
    fun `the schema updates the old USER table and can be applied twice`() {
        // The test container gives root the same password as its ordinary user.
        val url = environment.getRequiredProperty("spring.datasource.url")
        val password = environment.getRequiredProperty("spring.datasource.password")
        val root = JdbcTemplate(DriverManagerDataSource(url, "root", password))
        root.execute("CREATE DATABASE $DATABASE")
        try {
            val dataSource = DriverManagerDataSource(url.replace("/viv", "/$DATABASE"), "root", password)
            val jdbc = JdbcTemplate(dataSource)
            ResourceDatabasePopulator(ClassPathResource("schema-before-social.sql")).execute(dataSource)
            jdbc.update(
                "INSERT INTO USER (EMAIL, USERNAME, FIRST_NAME, LAST_NAME, PASSWORD, PROFILE_PIC, " +
                    "LAST_PASSWORD_UPDATE) VALUES ('old@example.com', 'old-user', 'Old', 'User', 'hash', 'p', NOW())"
            )

            val schema = ResourceDatabasePopulator(ClassPathResource("schema-mysql.sql"))
            schema.execute(dataSource)
            schema.execute(dataSource)

            val row = jdbc.queryForMap("SELECT * FROM USER")
            assertThat(row["USERNAME"]).isEqualTo("old-user")
            assertThat(row["PASSWORD"]).isEqualTo("hash")
            assertThat(row["PROFILE_PIC"]).isEqualTo("p")
            assertThat(row["SOCIAL_LOGIN"]).isEqualTo(false)
            assertThrows<DataIntegrityViolationException> { jdbc.update("UPDATE USER SET PASSWORD = NULL") }
            assertThat(jdbc.column("USER", "PASSWORD")["IS_NULLABLE"]).isEqualTo("YES")
            assertThat((jdbc.column("USER", "PROFILE_PIC")["CHARACTER_MAXIMUM_LENGTH"] as Number).toLong())
                .isEqualTo(1024L)
            assertThat(jdbc.column("USER_IDENTITY", "SUBJECT")["COLLATION_NAME"]).isEqualTo("ascii_bin")
        } finally {
            root.execute("DROP DATABASE $DATABASE")
        }
    }

    private fun JdbcTemplate.column(table: String, column: String): Map<String, Any?> =
        queryForMap(
            "SELECT * FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND COLUMN_NAME = ?",
            DATABASE, table, column
        )

    private companion object {
        const val DATABASE = "viv_before_social"
    }
}
