package cat.xlagunas.andrtc.call

class CallServiceImpl(
    private val callRepository: CallRepository
) : CallService {

    override fun createCall(userId: Long, calleeList: List<Long>): CallDto {
        val call = callRepository.createCall()
        callRepository.updateCallContact(call.callId, userId, true, CallRepository.Status.ACCEPTED)

        for (calleeId in calleeList) {
            callRepository.updateCallContact(call.callId, calleeId, false, CallRepository.Status.UNATTENDED)
        }

        return CallConverter.convertFrom(call)
    }

    override fun acceptCall(userId: Long, callId: String) {
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.ACCEPTED)
    }

    override fun rejectCall(userId: Long, callId: String) {
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.REJECTED)
    }

    override fun getCallDetails(userId: Long, callId: String): List<CallDetailsDto> =
        callRepository.getAttendees(callId, userId)
            .map(CallConverter::convertFrom)
}
