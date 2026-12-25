package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.token.TokenService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.slf4j.LoggerFactory
import retrofit2.HttpException
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.CompletionException

/** Fire and forget: a push that fails is logged, never reported to the caller. */
class PushNotificationServiceImpl(
    private val pushNotificationRepository: PushNotificationRepository,
    private val tokenService: TokenService,
    private val projectId: String,
    private val objectMapper: ObjectMapper
) : PushNotificationService {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun sendPush(pushTokenList: List<String>, message: PushMessageData) {
        // FCM only accepts string values, so params travels as JSON (what Android already parses)
        val data = mapOf(
            "eventType" to message.eventType.name,
            "params" to objectMapper.writeValueAsString(message.params)
        )
        pushTokenList.forEach { token ->
            pushNotificationRepository.sendPush(projectId, requestBody(token, data))
                .whenComplete { _, failure -> if (failure != null) onFailure(token, failure) }
        }
    }

    private fun requestBody(token: String, data: Map<String, String>): RequestBody =
        objectMapper.writeValueAsBytes(PushMessage(PushMessage.Message(token, data))).toRequestBody(JSON)

    // Device tokens are credentials of a sort: nothing here may log them.
    private fun onFailure(token: String, failure: Throwable) {
        val cause = (failure as? CompletionException)?.cause ?: failure
        if (cause !is HttpException) {
            log.warn("Push not delivered: {}", cause.javaClass.simpleName)
            return
        }
        val errorCode = fcmErrorCode(cause)
        log.warn("Push not delivered: HTTP {} {}", cause.code(), errorCode ?: "")
        if (errorCode == UNREGISTERED) {
            try {
                tokenService.removeUnregisteredToken(token)
            } catch (e: RuntimeException) {
                log.warn("Could not remove an unregistered push token: {}", e.javaClass.simpleName)
            }
        }
    }

    private fun fcmErrorCode(failure: HttpException): String? =
        try {
            val body = failure.response()?.errorBody()?.string().orEmpty()
            objectMapper.readTree(body).path("error").path("details")
                .firstNotNullOfOrNull { it.get("errorCode")?.asString() }
        } catch (e: java.io.IOException) {
            null
        } catch (e: JacksonException) {
            null
        }

    private companion object {
        const val UNREGISTERED = "UNREGISTERED"
        val JSON = "application/json; charset=UTF-8".toMediaType()
    }
}
