package cat.xlagunas.andrtc.call

interface CallRepository {
    fun createCall(): Conference

    fun updateCallContact(callId: String, userId: Long, isStarter: Boolean, status: Status)

    fun addCallContacts(callId: String, userIds: List<Long>, isStarter: Boolean, status: Status)

    fun getConferenceById(callId: String): Conference

    fun getAttendees(callId: String, userId: Long): List<JoinedConferenceAttendee>

    fun isParticipant(callId: String, userId: Long): Boolean

    enum class Status { ACCEPTED, REJECTED, UNATTENDED }
}
