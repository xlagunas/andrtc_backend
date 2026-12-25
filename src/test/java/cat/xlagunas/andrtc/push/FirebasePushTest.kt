package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.call.CallDto
import cat.xlagunas.andrtc.common.MessageType
import cat.xlagunas.andrtc.push.FakeFirebase.Companion.fcmError
import cat.xlagunas.andrtc.push.FakeFirebase.Companion.response
import cat.xlagunas.andrtc.token.TokenService
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.after
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.timeout
import org.mockito.Mockito.verify
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import java.nio.file.Files
import java.nio.file.Path
import java.util.Date

/** The real wiring from [PushConfiguration] against a local [FakeFirebase]. */
@ExtendWith(OutputCaptureExtension::class)
class FirebasePushTest {

    @TempDir
    lateinit var directory: Path

    private val mapper = ObjectMapper()
    private val tokenService: TokenService = mock(TokenService::class.java)
    private lateinit var firebase: FakeFirebase

    @BeforeEach
    fun setUp() {
        firebase = FakeFirebase()
    }

    @AfterEach
    fun tearDown() {
        firebase.close()
    }

    private fun service(credentialsFile: String = firebase.serviceAccountFile(directory).toString()) =
        PushConfiguration().providePushNotificationService(firebase.url, credentialsFile, tokenService)

    // ---- request shape -----------------------------------------------------------------

    @Test
    fun `sends to the v1 endpoint of the service account's project with an OAuth token`() {
        service().sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL))

        val request = firebase.takeSend()
        assertThat(request.method).isEqualTo("POST")
        assertThat(request.url.encodedPath).isEqualTo("/v1/projects/viv-test/messages:send")
        assertThat(request.headers["Authorization"]).isEqualTo("Bearer test-access-token")
        assertThat(request.headers["Content-Type"]).startsWith("application/json")
    }

    @Test
    fun `sends one request per device token`() {
        service().sendPush(listOf("device-1", "device-2"), PushMessageData(MessageType.CREATE_CALL))

        val tokens = List(2) { body(firebase.takeSend())["message"]["token"].asString() }
        assertThat(tokens).containsExactlyInAnyOrder("device-1", "device-2")
    }

    @Test
    fun `data carries the event type and the params as a JSON string`() {
        val params = mapOf("senderId" to 42L, "content" to mapOf("callId" to "abc"))

        service().sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL, params))

        val message = body(firebase.takeSend())["message"]
        val data = message["data"]
        assertThat(data.propertyNames()).containsExactlyInAnyOrder("eventType", "params")
        assertThat(data["eventType"].asString()).isEqualTo("CREATE_CALL")
        assertThat(data["params"].isString).isTrue()
        assertThat(mapper.readTree(data["params"].asString())).isEqualTo(mapper.readTree("""{"senderId":42,"content":{"callId":"abc"}}"""))
        assertThat(message.has("notification")).isFalse()
    }

    @Test
    fun `empty params are sent as an empty JSON object`() {
        service().sendPush(listOf("device-1"), PushMessageData(MessageType.ACCEPT_FRIENDSHIP))

        assertThat(body(firebase.takeSend())["message"]["data"]["params"].asString()).isEqualTo("{}")
    }

    /** Byte for byte: apps already installed parse this text. */
    @Test
    fun `the date of a call travels in milliseconds`() {
        val params = mapOf("content" to CallDto("room-1", Date(1765584000000)), "senderId" to 42L)

        service().sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL, params))

        val request = firebase.takeSend()
        assertThat(request.headers["Content-Type"]).isEqualTo("application/json; charset=UTF-8")
        assertThat(request.body!!.utf8()).isEqualTo(
            """{"message":{"token":"device-1","data":{"eventType":"CREATE_CALL",""" +
                """"params":"{\"content\":{\"callId\":\"room-1\",\"date\":1765584000000},\"senderId\":42}"},"android":{"priority":"HIGH"}}}"""
        )
    }

    // Normal priority waits while the phone is dozing, so the call would ring late or not at all.
    @Test
    fun `an incoming call is sent with high priority`() {
        service().sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL))

        assertThat(body(firebase.takeSend())["message"]["android"]).isEqualTo(mapper.readTree("""{"priority":"HIGH"}"""))
    }

    @Test
    fun `other events keep the default priority`() {
        val others = MessageType.entries - MessageType.CREATE_CALL

        others.forEach { type ->
            service().sendPush(listOf("device-1"), PushMessageData(type))

            assertThat(body(firebase.takeSend())["message"].has("android")).describedAs("$type").isFalse()
        }
    }

    @Test
    fun `nothing is sent when there are no device tokens`() {
        service().sendPush(emptyList(), PushMessageData(MessageType.CREATE_CALL))

        Thread.sleep(300)
        assertThat(firebase.receivedNothing()).isTrue()
    }

    // ---- errors ------------------------------------------------------------------------

    @Test
    fun `a token FCM reports as unregistered is removed, the others are kept`() {
        firebase.sendResponse = { if (it == "dead") fcmError(404, "UNREGISTERED") else response(200, "{}") }

        service().sendPush(listOf("alive", "dead"), PushMessageData(MessageType.CREATE_CALL))

        verify(tokenService, timeout(5000)).removeUnregisteredToken("dead")
        verify(tokenService, after(300).never()).removeUnregisteredToken("alive")
    }

    @Test
    fun `other errors do not remove the token`() {
        val errors = mapOf(
            "bad-request" to fcmError(400, "INVALID_ARGUMENT"),
            "other-sender" to fcmError(403, "SENDER_ID_MISMATCH"),
            "wrong-project" to response(404, """{"error":{"code":404,"status":"NOT_FOUND"}}"""),
            "not-json" to response(404, "<html>nope</html>"),
            "outage" to response(500)
        )
        firebase.sendResponse = { errors.getValue(it) }

        service().sendPush(errors.keys.toList(), PushMessageData(MessageType.CREATE_CALL))

        repeat(errors.size) { firebase.takeSend() }
        verify(tokenService, after(500).never()).removeUnregisteredToken(anyString())
    }

    @Test
    fun `failures are logged with their error code but without any token`(output: CapturedOutput) {
        firebase.sendResponse = { fcmError(403, "SENDER_ID_MISMATCH") }

        service().sendPush(listOf("secret-device-token"), PushMessageData(MessageType.CREATE_CALL))

        firebase.takeSend()
        awaitOutput(output, "SENDER_ID_MISMATCH")
        assertThat(output.all).doesNotContain("secret-device-token", FakeFirebase.ACCESS_TOKEN)
    }

    @Test
    fun `failures without a JSON body are logged too`(output: CapturedOutput) {
        val errors = mapOf("html" to response(404, "<html>nope</html>"), "empty" to response(500))
        firebase.sendResponse = { errors.getValue(it) }

        service().sendPush(errors.keys.toList(), PushMessageData(MessageType.CREATE_CALL))

        awaitOutput(output, "Push not delivered: HTTP 404")
        awaitOutput(output, "Push not delivered: HTTP 500")
    }

    @Test
    fun `a rejected service account does not reach the caller and is logged`(output: CapturedOutput) {
        firebase.tokenResponse = response(400, """{"error":"invalid_grant"}""")

        assertThatCode { service().sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL)) }
            .doesNotThrowAnyException()

        awaitOutput(output, "Push not delivered")
    }

    // ---- without credentials -------------------------------------------------------------

    @Test
    fun `without a credentials file push is off`() {
        listOf("", directory.resolve("missing.json").toString(), directory.toString()).forEach {
            service(it).sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL))
        }

        Thread.sleep(300)
        assertThat(firebase.receivedNothing()).isTrue()
    }

    @Test
    fun `an unreadable credentials file leaves push off without printing its content`(output: CapturedOutput) {
        val file = Files.writeString(directory.resolve("broken.json"), """{"private_key": TOPSECRET""")

        service(file.toString()).sendPush(listOf("device-1"), PushMessageData(MessageType.CREATE_CALL))

        assertThat(output.all).contains("Push notifications are off").doesNotContain("TOPSECRET")
        assertThat(firebase.receivedNothing()).isTrue()
    }

    // ---- helpers -----------------------------------------------------------------------

    private fun body(request: mockwebserver3.RecordedRequest): JsonNode = mapper.readTree(request.body!!.utf8())

    private fun awaitOutput(output: CapturedOutput, text: String) {
        val deadline = System.currentTimeMillis() + 5000
        while (!output.all.contains(text) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertThat(output.all).contains(text)
    }
}
