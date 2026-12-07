package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.AndrtcApplication
import cat.xlagunas.andrtc.common.MessageType
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

/**
 * Contract tests for the Firebase client. The real wiring from [AndrtcApplication]
 * (auth interceptor, OkHttp client, Retrofit + Jackson) talks to a local [MockWebServer],
 * so request shape and failure handling are verified without touching the network.
 */
class FirebasePushClientTest {

    private val mapper = ObjectMapper()
    private lateinit var server: MockWebServer
    private lateinit var repository: PushNotificationRepository
    private lateinit var service: PushNotificationService

    @BeforeEach
    fun setUp() {
        server = MockWebServer().apply { start() }

        val app = AndrtcApplication().apply {
            baseUrl = server.url("/").toString()
            firebaseKeyword = "key=TEST-KEY"
        }
        val client = app.provideOkClient(app.provideAuthenticationInterceptor())
        repository = app.providePushRepository(client)
        service = PushNotificationServiceImpl(repository)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    // ---- request shape -----------------------------------------------------------------

    @Test
    fun `sends a POST to the legacy FCM send endpoint`() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())

        service.sendPush(listOf("token-1"), PushMessageData(MessageType.CREATE_CALL))

        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertThat(request.method).isEqualTo("POST")
        assertThat(request.url.encodedPath).isEqualTo("/fcm/send")
    }

    @Test
    fun `authenticates with the configured key and sends JSON`() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())

        service.sendPush(listOf("token-1"), PushMessageData(MessageType.CREATE_CALL))

        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertThat(request.headers["Authorization"]).isEqualTo("key=TEST-KEY")
        assertThat(request.headers["Content-Type"]).startsWith("application/json")
    }

    @Test
    fun `body carries every registration id and the event type`() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())

        service.sendPush(listOf("token-1", "token-2"), PushMessageData(MessageType.ACCEPT_FRIENDSHIP))

        val body = recordedBody()
        assertThat(body["registration_ids"].map { it.asText() }).containsExactly("token-1", "token-2")
        assertThat(body["data"]["eventType"].asText()).isEqualTo("ACCEPT_FRIENDSHIP")
        assertThat(body["data"]["params"].isEmpty).isTrue()
    }

    @Test
    fun `body carries the message params`() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val params = mapOf("senderId" to 42L, "content" to mapOf("callId" to "abc"))

        service.sendPush(listOf("token-1"), PushMessageData(MessageType.ACCEPT_CALL, params))

        val data = recordedBody()["data"]["params"]
        assertThat(data["senderId"].asLong()).isEqualTo(42L)
        assertThat(data["content"]["callId"].asText()).isEqualTo("abc")
    }

    // ---- failure handling --------------------------------------------------------------

    @Test
    fun `a 200 response completes the future`() {
        server.enqueue(MockResponse.Builder().code(200).body("""{"success":1}""").build())

        val response = repository.sendPush(PushMessage(listOf("t"), PushMessageData(MessageType.CREATE_CALL)))
            .get(5, TimeUnit.SECONDS)

        assertThat(response.string()).contains("success")
    }

    @Test
    fun `an invalid key (401) completes the future exceptionally`() {
        server.enqueue(MockResponse.Builder().code(401).build())

        val failure = failureOf()

        assertThat(failure.cause).isInstanceOf(HttpException::class.java)
        assertThat((failure.cause as HttpException).code()).isEqualTo(401)
    }

    @Test
    fun `a Firebase outage (500) completes the future exceptionally`() {
        server.enqueue(MockResponse.Builder().code(500).build())

        val failure = failureOf()

        assertThat((failure.cause as HttpException).code()).isEqualTo(500)
    }

    @Test
    fun `an unreachable server completes the future with an IO error`() {
        server.close()

        val failure = failureOf()

        assertThat(failure.cause).isInstanceOf(IOException::class.java)
    }

    @Test
    fun `a connection dropped by the server completes the future with an IO error`() {
        // OkHttp transparently retries once on a broken connection, so drop both attempts
        repeat(2) { server.enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build()) }

        val failure = failureOf()

        assertThat(failure.cause).isInstanceOf(IOException::class.java)
    }

    @Test
    fun `the service never throws when Firebase fails, errors are swallowed`() {
        server.enqueue(MockResponse.Builder().code(500).build())

        // Documents current behaviour: controllers cannot tell that a push was lost,
        // because PushNotificationServiceImpl fires the request and ignores the future.
        assertThatCode { service.sendPush(listOf("t"), PushMessageData(MessageType.CREATE_CALL)) }
            .doesNotThrowAnyException()
        assertThat(server.takeRequest(5, TimeUnit.SECONDS)).isNotNull()
    }

    // ---- helpers -----------------------------------------------------------------------

    private fun recordedBody(): JsonNode {
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        return mapper.readTree(request.body!!.utf8())
    }

    private fun failureOf(): ExecutionException {
        val future = repository.sendPush(PushMessage(listOf("t"), PushMessageData(MessageType.CREATE_CALL)))
        try {
            future.get(5, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            return e
        }
        throw AssertionError("expected the push to fail")
    }
}
