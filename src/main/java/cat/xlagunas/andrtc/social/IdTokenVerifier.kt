package cat.xlagunas.andrtc.social

/** What a verified ID token says about its owner. */
data class VerifiedIdentity(
    val provider: String,
    val subject: String,
    val nonce: String,
    val email: String?,
    val emailVerified: Boolean,
    val firstName: String?,
    val lastName: String?,
    val picture: String?
)

fun interface IdTokenVerifier {
    /** Throws [SocialException] when the token is not valid, or cannot be checked right now. */
    fun verify(idToken: String): VerifiedIdentity
}
