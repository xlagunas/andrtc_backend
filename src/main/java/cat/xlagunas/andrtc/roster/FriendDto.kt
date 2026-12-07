package cat.xlagunas.andrtc.roster

data class FriendDto(
    val id: Long = 0,
    val username: String? = null,
    val name: String? = null,
    val email: String? = null,
    val profilePic: String? = null,
    val status: FriendshipStatus? = null
)
