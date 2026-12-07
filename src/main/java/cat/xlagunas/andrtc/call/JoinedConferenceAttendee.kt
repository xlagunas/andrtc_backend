package cat.xlagunas.andrtc.call

import cat.xlagunas.andrtc.roster.JoinedRoster

data class JoinedConferenceAttendee(
    val isStarter: Boolean = false,
    val roster: JoinedRoster? = null
)
