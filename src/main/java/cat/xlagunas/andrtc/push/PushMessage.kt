package cat.xlagunas.andrtc.push

import com.fasterxml.jackson.annotation.JsonInclude

/** Body of an FCM HTTP v1 `messages:send` request: one data message to one device. */
data class PushMessage(val message: Message) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Message(val token: String, val data: Map<String, String>, val android: AndroidConfig? = null)

    data class AndroidConfig(val priority: String)
}
