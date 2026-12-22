package cat.xlagunas.andrtc.push

/** Used when there are no Firebase credentials: the server works, devices are not notified. */
class DisabledPushNotificationService : PushNotificationService {
    override fun sendPush(pushTokenList: List<String>, message: PushMessageData) = Unit
}
