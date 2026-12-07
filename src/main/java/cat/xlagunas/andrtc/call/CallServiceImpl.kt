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
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.ACCEPTED)
    }

    override fun rejectCall(userId: Long, callId: String) {
        callRepository.updateCallContact(callId, userId, false, CallRepository.Status.REJECTED)
    }

    override fun getCallDetails(userId: Long, callId: String): List<CallDetailsDto> =
        callRepository.getAttendees(callId, userId)
            .map(CallConverter::convertFrom)
}
