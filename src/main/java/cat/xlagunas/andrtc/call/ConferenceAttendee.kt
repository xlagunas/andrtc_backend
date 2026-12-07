package cat.xlagunas.andrtc.call

data class ConferenceAttendee(
    val id: Long = 0,
    val conferenceId: String? = null,
    val participantId: Long = 0,
    val isStarter: Boolean = false
)
