package cat.xlagunas.andrtc

import cat.xlagunas.andrtc.call.CallDto
import cat.xlagunas.andrtc.common.MessageType
import cat.xlagunas.andrtc.push.PushMessageData
import cat.xlagunas.andrtc.push.PushNotificationService
import com.fasterxml.jackson.databind.ObjectMapper
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.matchesPattern
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.mockito.Mockito.mockingDetails
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/**
 * Black-box tests of the REST API through the whole stack (security, controllers, services, MariaDB).
 * Push notifications are mocked so nothing leaves the JVM.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ControllersIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Value("\${jwt.header}")
    private lateinit var tokenHeader: String

    @MockitoBean
    private lateinit var pushNotificationService: PushNotificationService

    private class TestUser(val id: Long, val username: String, val password: String, val token: String)

    // ---- /user -------------------------------------------------------------------------

    @Test
    fun `get user returns the authenticated profile without exposing the password`() {
        val user = createUser()

        mockMvc.perform(get("/user/").header(tokenHeader, user.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(user.id))
            .andExpect(jsonPath("$.username").value(user.username))
            .andExpect(jsonPath("$.firstname").value("Test"))
            .andExpect(jsonPath("$.password").doesNotExist())
    }

    @Test
    fun `changing the password allows login with the new one only`() {
        val user = createUser()

        mockMvc.perform(
            post("/user/password").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("password" to "brand-new-pass"))
        ).andExpect(status().isOk)

        login(user.username, "brand-new-pass").andExpect(status().isOk)
        login(user.username, user.password).andExpect(status().is4xxClientError)
    }

    @Test
    fun `changing the password without a password returns 409`() {
        val user = createUser()

        mockMvc.perform(
            post("/user/password").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        ).andExpect(status().isConflict)
    }

    @Test
    fun `updating the thumbnail is reflected in the profile`() {
        val user = createUser()

        mockMvc.perform(
            post("/user/thumbnail").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("profilePic" to "https://example.com/me.png"))
        ).andExpect(status().isOk)

        mockMvc.perform(get("/user/").header(tokenHeader, user.token))
            .andExpect(jsonPath("$.profilePic").value("https://example.com/me.png"))
    }

    @Test
    fun `updating the thumbnail without a picture returns 409`() {
        val user = createUser()

        mockMvc.perform(
            post("/user/thumbnail").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        ).andExpect(status().isConflict)
    }

    // ---- /contact ----------------------------------------------------------------------

    @Test
    fun `friendship request lifecycle between two users`() {
        val alice = createUser()
        val bob = createUser()

        mockMvc.perform(put("/contact/${bob.id}").header(tokenHeader, alice.token))
            .andExpect(status().isCreated)
        assertEquals(1, pushesSent())

        mockMvc.perform(post("/contact/${alice.id}/accept").header(tokenHeader, bob.token))
            .andExpect(status().isOk)

        mockMvc.perform(get("/contact/list/ACCEPTED").header(tokenHeader, bob.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[?(@.id == ${alice.id})]").exists())
    }

    @Test
    fun `contact list is empty for a new user`() {
        val user = createUser()

        mockMvc.perform(get("/contact/list").header(tokenHeader, user.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$").isEmpty)
    }

    @Test
    fun `contact list rejects an unknown status filter`() {
        val user = createUser()

        mockMvc.perform(get("/contact/list/NOT_A_STATUS").header(tokenHeader, user.token))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `searching contacts by username returns matching users`() {
        val searcher = createUser()
        val target = createUser()

        mockMvc.perform(get("/contact/search/${target.username}").header(tokenHeader, searcher.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[?(@.username == '${target.username}')]").exists())
    }

    @Test
    fun `searching contacts by last name and first name returns matching users`() {
        val searcher = createUser()
        val target = createUser()

        mockMvc.perform(
            get("/contact/search/{name}", "User Test ${target.username}").header(tokenHeader, searcher.token)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(target.id))
    }

    // ---- who sees what -----------------------------------------------------------------

    @Test
    fun `search never returns the picture or the email of another user`() {
        val searcher = createUser()
        val target = createUserWithPicture()

        listOf(target.username, "${target.username}@example.com").forEach { query ->
            mockMvc.perform(get("/contact/search/{name}", query).header(tokenHeader, searcher.token))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$[0].id").value(target.id))
                .andExpect(jsonPath("$[0].name").value("Test User"))
                .andExpect(jsonPath("$[0].profilePic").value(nullValue()))
                .andExpect(jsonPath("$[0].email").value(""))
        }
    }

    @Test
    fun `pictures are hidden on both sides until the friendship is accepted`() {
        val alice = createUserWithPicture()
        val bob = createUserWithPicture()
        requestFriendship(alice, bob)

        expectContactPicture(alice, "REQUESTED", null)
        expectContactPicture(bob, "PENDING", null)

        accept(bob, alice).andExpect(status().isOk)

        expectContactPicture(alice, "ACCEPTED", PICTURE)
        expectContactPicture(bob, "ACCEPTED", PICTURE)
    }

    @Test
    fun `the picture is hidden again when the friendship ends`() {
        val alice = createUser()
        val bob = createUserWithPicture()
        requestFriendship(alice, bob)
        accept(bob, alice).andExpect(status().isOk)

        mockMvc.perform(post("/contact/${alice.id}/reject").header(tokenHeader, bob.token))
            .andExpect(status().isOk)

        mockMvc.perform(get("/contact/search/${bob.username}").header(tokenHeader, alice.token))
            .andExpect(jsonPath("$[0].id").value(bob.id))
            .andExpect(jsonPath("$[0].profilePic").value(nullValue()))
    }

    @Test
    fun `only who receives a friendship request can accept it`() {
        val alice = createUser()
        val bob = createUserWithPicture()
        requestFriendship(alice, bob)

        accept(alice, bob).andExpect(status().isConflict)

        expectContactPicture(alice, "REQUESTED", null)
    }

    @Test
    fun `accepting without a request returns 409 and sends no push`() {
        val alice = createUser()
        val bob = createUser()

        accept(alice, bob).andExpect(status().isConflict)

        assertEquals(0, pushesSent())
    }

    @Test
    fun `accepting twice is harmless`() {
        val alice = createUser()
        val bob = createUser()
        requestFriendship(alice, bob)

        accept(bob, alice).andExpect(status().isOk)
        accept(bob, alice).andExpect(status().isOk)
    }

    @Test
    fun `a relationship status cannot be set directly`() {
        val alice = createUser()

        mockMvc.perform(post("/contact/${alice.id}/update/ACCEPTED").header(tokenHeader, alice.token))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `call attendees show pictures of friends only and no emails`() {
        val caller = createUser()
        val friend = createUserWithPicture()
        val stranger = createUserWithPicture()
        requestFriendship(caller, friend)
        accept(friend, caller).andExpect(status().isOk)
        val callId = createCall(caller, friend, stranger)

        mockMvc.perform(get("/call/$callId/attendees").header(tokenHeader, caller.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[?(@.id == ${friend.id})].profilePic").value(PICTURE))
            .andExpect(jsonPath("$[?(@.id == ${stranger.id})].profilePic").value(contains(nullValue())))
            .andExpect(jsonPath("$[?(@.email != '')]").isEmpty)
    }

    @Test
    fun `who was not invited cannot see, join or reject a call`() {
        val outsider = createUser()
        val callId = createCall(createUser(), createUser())
        val pushesBefore = pushesSent()

        mockMvc.perform(get("/call/$callId/attendees").header(tokenHeader, outsider.token))
            .andExpect(status().isNotFound)
        mockMvc.perform(post("/call/$callId/join").header(tokenHeader, outsider.token))
            .andExpect(status().isNotFound)
        mockMvc.perform(post("/call/$callId/reject").header(tokenHeader, outsider.token))
            .andExpect(status().isNotFound)

        assertEquals(pushesBefore, pushesSent())
    }

    // ---- /token ------------------------------------------------------------------------

    @Test
    fun `push token can be registered and removed`() {
        val user = createUser()
        val body = json("value" to "fcm-${UUID.randomUUID()}", "platform" to "ANDROID")

        mockMvc.perform(
            put("/token/").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON).content(body)
        ).andExpect(status().isOk)

        mockMvc.perform(
            delete("/token/").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON).content(body)
        ).andExpect(status().isOk)
    }

    @Test
    fun `registering the same push token twice returns 409`() {
        val user = createUser()
        val body = json("value" to "fcm-${UUID.randomUUID()}", "platform" to "ANDROID")
        fun register() = mockMvc.perform(
            put("/token/").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON).content(body)
        )

        register().andExpect(status().isOk)
        register().andExpect(status().isConflict)
    }

    @Test
    fun `reject and attendees endpoints resolve the call id from the path`() {
        val caller = createUser()
        val callee = createUser()
        val callId = objectMapper.readTree(
            mockMvc.perform(
                put("/call/").header(tokenHeader, caller.token).contentType(MediaType.APPLICATION_JSON)
                    .content("""{"participants":[{"id":${callee.id}}]}""")
            ).andReturn().response.contentAsString
        )["callId"].asText()

        mockMvc.perform(get("/call/$callId/attendees").header(tokenHeader, callee.token))
            .andExpect(status().isOk)
        mockMvc.perform(post("/call/$callId/reject").header(tokenHeader, callee.token))
            .andExpect(status().isOk)
    }

    @Test
    fun `registering a push token with a malformed body returns 400`() {
        val user = createUser()

        mockMvc.perform(
            put("/token/").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON).content("not json")
        ).andExpect(status().isBadRequest)
    }

    // ---- /call -------------------------------------------------------------------------

    @Test
    fun `creating a call returns its id and notifies the participants`() {
        val caller = createUser()
        val callee = createUser()

        mockMvc.perform(
            put("/call/").header(tokenHeader, caller.token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"participants":[{"id":${callee.id}}]}""")
        ).andExpect(status().isOk)
            .andExpect(jsonPath("$.callId").isNotEmpty)

        assertEquals(1, pushesSent())
    }

    @Test
    fun `creating a call pushes the caller id to the participants`() {
        val caller = createUser()
        val callee = createUser()

        val callId = objectMapper.readTree(
            mockMvc.perform(
                put("/call/").header(tokenHeader, caller.token).contentType(MediaType.APPLICATION_JSON)
                    .content("""{"participants":[{"id":${callee.id}}]}""")
            ).andExpect(status().isOk).andReturn().response.contentAsString
        )["callId"].asText()

        val messageData = mockingDetails(pushNotificationService).invocations
            .single { it.method.name == "sendPush" }
            .arguments[1] as PushMessageData
        assertEquals(MessageType.CREATE_CALL, messageData.eventType)
        assertEquals(caller.id, messageData.params["senderId"])
        assertEquals(callId, (messageData.params["content"] as CallDto).callId)
    }

    @Test
    fun `creating a call with a malformed body returns 400 and sends no push`() {
        val caller = createUser()

        mockMvc.perform(
            put("/call/").header(tokenHeader, caller.token)
                .contentType(MediaType.APPLICATION_JSON).content("{")
        ).andExpect(status().isBadRequest)

        assertEquals(0, pushesSent())
    }

    @Test
    fun `registering an already existing username returns 409`() {
        val user = createUser()

        mockMvc.perform(
            put("/user/").contentType(MediaType.APPLICATION_JSON).content(
                json(
                    "username" to user.username, "password" to "x", "firstname" to "T",
                    "lastname" to "U", "email" to "other-${user.username}@example.com"
                )
            )
        ).andExpect(status().isConflict)
    }

    @Test
    fun `joining a call through its documented URL succeeds`() {
        val caller = createUser()
        val callee = createUser()
        val callId = objectMapper.readTree(
            mockMvc.perform(
                put("/call/").header(tokenHeader, caller.token).contentType(MediaType.APPLICATION_JSON)
                    .content("""{"participants":[{"id":${callee.id}}]}""")
            ).andReturn().response.contentAsString
        )["callId"].asText()

        mockMvc.perform(post("/call/$callId/join").header(tokenHeader, callee.token))
            .andExpect(status().isOk)
    }

    @Test
    fun `ice servers carry a turn credential of the user who asks`() {
        val user = createUser()

        mockMvc.perform(get("/call/ice-servers").header(tokenHeader, user.token))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.iceServers[0].urls[0]").value("stun:turn.test:3478"))
            .andExpect(jsonPath("$.iceServers[0].username").doesNotExist())
            .andExpect(jsonPath("$.iceServers[1].urls[0]").value("turn:turn.test:3478?transport=udp"))
            .andExpect(jsonPath("$.iceServers[1].username").value(matchesPattern("\\d+:${user.id}")))
            .andExpect(jsonPath("$.iceServers[1].credential").isNotEmpty)
    }

    @Test
    fun `ice servers need a session`() {
        mockMvc.perform(get("/call/ice-servers")).andExpect(status().isUnauthorized)
    }

    // ---- helpers -----------------------------------------------------------------------

    // Mockito matchers return null, which Kotlin's non-null parameters reject: inspect invocations instead
    private fun pushesSent() =
        mockingDetails(pushNotificationService).invocations.count { it.method.name == "sendPush" }

    private fun json(vararg pairs: Pair<String, Any>) = objectMapper.writeValueAsString(mapOf(*pairs))

    private fun login(username: String, password: String) = mockMvc.perform(
        post("/auth").contentType(MediaType.APPLICATION_JSON)
            .content(json("username" to username, "password" to password))
    )

    private fun requestFriendship(from: TestUser, to: TestUser) {
        mockMvc.perform(put("/contact/${to.id}").header(tokenHeader, from.token)).andExpect(status().isCreated)
    }

    private fun accept(who: TestUser, from: TestUser) =
        mockMvc.perform(post("/contact/${from.id}/accept").header(tokenHeader, who.token))

    private fun expectContactPicture(viewer: TestUser, status: String, picture: String?) {
        listOf("/contact/list", "/contact/list/$status").forEach { url ->
            mockMvc.perform(get(url).header(tokenHeader, viewer.token))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value(status))
                .andExpect(jsonPath("$[0].profilePic").value(picture))
                .andExpect(jsonPath("$[0].email").value(""))
        }
    }

    private fun createCall(caller: TestUser, vararg callees: TestUser): String {
        val participants = callees.joinToString(",") { """{"id":${it.id}}""" }
        return objectMapper.readTree(
            mockMvc.perform(
                put("/call/").header(tokenHeader, caller.token).contentType(MediaType.APPLICATION_JSON)
                    .content("""{"participants":[$participants]}""")
            ).andExpect(status().isOk).andReturn().response.contentAsString
        )["callId"].asText()
    }

    private fun createUserWithPicture(): TestUser = createUser().also { user ->
        mockMvc.perform(
            post("/user/thumbnail").header(tokenHeader, user.token)
                .contentType(MediaType.APPLICATION_JSON).content(json("profilePic" to PICTURE))
        ).andExpect(status().isOk)
    }

    private fun createUser(): TestUser {
        val username = "user-" + UUID.randomUUID().toString().take(12)
        val password = "s3cret-pass"
        mockMvc.perform(
            put("/user/").contentType(MediaType.APPLICATION_JSON).content(
                json(
                    "username" to username, "password" to password,
                    "firstname" to "Test", "lastname" to "User", "email" to "$username@example.com"
                )
            )
        ).andExpect(status().isCreated)

        val token = "Bearer " + objectMapper.readTree(
            login(username, password).andExpect(status().isOk).andReturn().response.contentAsString
        )["token"].asText()

        val id = objectMapper.readTree(
            mockMvc.perform(get("/user/").header(tokenHeader, token)).andReturn().response.contentAsString
        )["id"].asLong()

        return TestUser(id, username, password, token)
    }

    private companion object {
        const val PICTURE = "https://example.com/me.png"
    }
}
