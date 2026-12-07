package cat.xlagunas.andrtc.support

import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.testcontainers.containers.MySQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * Points every Spring test context at a real MariaDB (the same image production runs, see
 * docker-compose.yml) loaded with the production schema, instead of an in-memory look-alike.
 *
 * Registered through META-INF/spring.factories so test classes need no annotation. The container
 * is a JVM-wide singleton: started on first use and reaped by Testcontainers' Ryuk when the JVM exits.
 */
class MariaDbContainerInitializer : ApplicationContextInitializer<ConfigurableApplicationContext> {

    override fun initialize(applicationContext: ConfigurableApplicationContext) {
        TestPropertyValues.of(
            "spring.datasource.url=${container.jdbcUrl}",
            "spring.datasource.username=${container.username}",
            "spring.datasource.password=${container.password}",
            "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver"
        ).applyTo(applicationContext)
    }

    private companion object {
        // Same image as docker-compose.yml; MySQLContainer only needs to be told it is MySQL-compatible.
        val container: MySQLContainer<*> by lazy {
            MySQLContainer(
                DockerImageName.parse("mariadb:12").asCompatibleSubstituteFor("mysql")
            ).withDatabaseName("viv").also { it.start() }
        }
    }
}
