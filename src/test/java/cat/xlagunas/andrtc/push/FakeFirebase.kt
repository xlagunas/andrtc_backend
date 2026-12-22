package cat.xlagunas.andrtc.push

import com.fasterxml.jackson.databind.ObjectMapper
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Local stand-in for Google: the OAuth token endpoint and the FCM send endpoint. The service
 * account file it writes is generated on the fly and points its token_uri here.
 */
class FakeFirebase : AutoCloseable {

    private val server = MockWebServer()
    private val sends = LinkedBlockingQueue<RecordedRequest>()

    /** What FCM answers for each device token; 200 unless told otherwise. */
    var sendResponse: (deviceToken: String) -> MockResponse = { response(200, """{"name":"projects/p/messages/1"}""") }
    var tokenResponse: MockResponse =
        response(200, """{"access_token":"$ACCESS_TOKEN","token_type":"Bearer","expires_in":3600}""")

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath == "/oauth/token") return tokenResponse
                sends.add(request)
                return sendResponse(ObjectMapper().readTree(request.body!!.utf8())["message"]["token"].asText())
            }
        }
        server.start()
    }

    val url: String get() = server.url("/").toString()

    fun serviceAccountFile(directory: Path): Path {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private
        val pem = "-----BEGIN PRIVATE KEY-----\n" +
            Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(key.encoded) +
            "\n-----END PRIVATE KEY-----\n"
        val json = ObjectMapper().writeValueAsString(
            mapOf(
                "type" to "service_account",
                "project_id" to PROJECT_ID,
                "private_key_id" to "test-key-id",
                "private_key" to pem,
                "client_email" to "push@$PROJECT_ID.iam.gserviceaccount.com",
                "client_id" to "1",
                "token_uri" to url + "oauth/token"
            )
        )
        return Files.writeString(directory.resolve("service-account.json"), json)
    }

    fun takeSend(): RecordedRequest = checkNotNull(sends.poll(5, TimeUnit.SECONDS)) { "no push was sent" }

    fun receivedNothing(): Boolean = server.requestCount == 0

    override fun close() = server.close()

    companion object {
        const val PROJECT_ID = "viv-test"
        const val ACCESS_TOKEN = "test-access-token"

        fun response(code: Int, body: String = ""): MockResponse =
            MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

        fun fcmError(code: Int, errorCode: String): MockResponse = response(
            code,
            """{"error":{"code":$code,"message":"x","status":"X","details":[
              {"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"$errorCode"}]}}"""
        )
    }
}
