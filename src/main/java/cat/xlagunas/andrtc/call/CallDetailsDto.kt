package cat.xlagunas.andrtc.call

data class CallDetailsDto(
    val id: Long = 0,
    val username: String? = null,
    val name: String? = null,
    val email: String? = null,
    val profilePic: String? = null,
    val status: String? = null,
    val isStarter: Boolean = false
)
