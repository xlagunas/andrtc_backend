package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID

/** How the server is deployed before Google is set up: no client IDs. */
@SpringBootTest(properties = ["social.google.client-ids="])
@AutoConfigureMockMvc
class SocialDisabledIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var userRepository: UserRepository

    @Test
    fun `google is unsupported`() {
        mockMvc.post("/auth/social") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"provider":"google","idToken":"x"}"""
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("UNSUPPORTED_PROVIDER") }
        }
    }

    @Test
    fun `password login still works`() {
        val username = "u-" + UUID.randomUUID().toString().take(12)
        userRepository.insertUser(
            User(username, "Test", "User", "$username@example.com", null, password = "s3cret", modifiedDate = null)
        )

        mockMvc.post("/auth") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"username":"$username","password":"s3cret"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.token") { isNotEmpty() }
        }
    }
}
