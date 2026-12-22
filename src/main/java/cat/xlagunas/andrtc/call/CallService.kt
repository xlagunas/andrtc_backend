package cat.xlagunas.andrtc.call

/** Everything about an existing call is only for its participants; others get [CallNotFoundException]. */
interface CallService {
    fun createCall(userId: Long, calleeList: List<Long>): CallDto

    fun acceptCall(userId: Long, callId: String)

    fun rejectCall(userId: Long, callId: String)

    /*Returns a list of users that are already in the conference and have accepted it
    (note self user should not be in the list)*/
    fun getCallDetails(userId: Long, callId: String): List<CallDetailsDto>
}
