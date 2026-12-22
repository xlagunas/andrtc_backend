package cat.xlagunas.andrtc.roster

/** Another user as seen by the authenticated one. */
data class JoinedRoster(
    val id: Long = 0,
    val username: String? = null,
    val name: String? = null,
    /** Always empty: emails are private. The field stays because the app requires it. */
    val email: String = "",
    val profilePic: String? = null,
    val status: String? = null
)
