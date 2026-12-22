package cat.xlagunas.andrtc.call

import org.springframework.transaction.annotation.Transactional

open class CallServiceImpl(
    private val callRepository: CallRepository
) : CallService {

    @Transactional
    override fun createCall(userId: Long, calleeList: List<Long>): CallDto {
        val call = callRepository.createCall()
        callRepository.addCallContacts(call.callId, listOf(userId), true, CallRepository.Status.ACCEPTED)
        callRepository.addCallContacts(call.callId, calleeList, false, CallRepository.Status.UNATTENDED)

        return CallConverter.convertFrom(call)
    }

    override fun acceptCall(userId: Long, callId: String) {
        requireParticipant(userId, callId)
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.ACCEPTED)
    }

    override fun rejectCall(userId: Long, callId: String) {
        requireParticipant(userId, callId)
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.REJECTED)
    }

    override fun getCallDetails(userId: Long, callId: String): List<CallDetailsDto> {
        requireParticipant(userId, callId)
        return callRepository.getAttendees(callId, userId).map(CallConverter::convertFrom)
    }

    private fun requireParticipant(userId: Long, callId: String) {
        if (!callRepository.isParticipant(callId, userId)) throw CallNotFoundException()
    }
}
