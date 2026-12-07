package cat.xlagunas.andrtc.call

data class CallMessageDto(
    val sender: Long,
    val status: Status
) {
    enum class Status { JOINED, REJECTED }
}
