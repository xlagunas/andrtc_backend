package cat.xlagunas.andrtc.call

object CallConverter {
    fun convertFrom(conference: Conference): CallDto =
        CallDto(conference.callId, conference.date)

    fun convertFrom(callDto: CallDto): Conference =
        Conference(callDto.callId, callDto.date)

    fun convertFrom(attendee: JoinedConferenceAttendee): CallDetailsDto {
        val roster = attendee.roster
        return CallDetailsDto(
            isStarter = attendee.isStarter,
            id = roster?.id ?: 0,
            username = roster?.username,
            name = roster?.name,
            email = roster?.email,
            profilePic = roster?.profilePic,
            status = roster?.status
        )
    }
}
