package cat.xlagunas.andrtc.push

/** Body of an FCM HTTP v1 `messages:send` request: one data message to one device. */
data class PushMessage(val message: Message) {
    data class Message(val token: String, val data: Map<String, String>)
}
