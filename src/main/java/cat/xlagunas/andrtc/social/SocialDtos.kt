package cat.xlagunas.andrtc.social

/** Prefilled data for the registration form of a new user. */
data class Suggestion(
    val username: String?,
    val firstname: String?,
    val lastname: String?,
    val email: String,
    val profilePic: String?
)
