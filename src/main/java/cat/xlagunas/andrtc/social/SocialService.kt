package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserService

/** Logs in with an ID token from an outside provider. Accounts are never matched by email. */
class SocialService(
    private val verifiers: Map<String, IdTokenVerifier>,
    private val nonces: NonceService,
    private val identities: IdentityRepository,
    private val usernames: UsernameProposer,
    private val userRepository: UserRepository,
    private val userService: UserService,
    private val jwtTokenUtil: JwtTokenUtil
) {

    fun login(request: SocialRequest): SocialResult {
        val identity = verified(request.provider, request.idToken)
        identities.findUserId(identity.provider, identity.subject)?.let { return startSession(it, identity) }

        val email = newUserEmail(identity)
        return SocialResult(
            SocialStatus.REGISTRATION_REQUIRED,
            suggestion = Suggestion(
                username = usernames.propose(email, identity.firstName, identity.lastName),
                firstname = identity.firstName,
                lastname = identity.lastName,
                email = email,
                profilePic = PicturePolicy.accepted(identity.picture)
            )
        )
    }

    /** It does not spend the nonce: the token can be sent again until something succeeds with it. */
    private fun verified(provider: String?, idToken: String?): VerifiedIdentity {
        if (provider.isNullOrBlank() || idToken.isNullOrBlank()) fail(SocialErrorCode.INVALID_REQUEST)
        val verifier = verifiers[provider] ?: fail(SocialErrorCode.UNSUPPORTED_PROVIDER)
        val identity = verifier.verify(idToken)
        if (!nonces.isUsable(identity.nonce)) fail(SocialErrorCode.INVALID_TOKEN)
        return identity
    }

    /** The email of somebody without an account here, when it can be used to create one. */
    private fun newUserEmail(identity: VerifiedIdentity): String {
        val email = identity.email
        if (email == null || !identity.emailVerified) fail(SocialErrorCode.EMAIL_NOT_VERIFIED)
        if (userRepository.emailExists(email)) fail(SocialErrorCode.EMAIL_IN_USE)
        return email
    }

    private fun startSession(userId: Long, identity: VerifiedIdentity): SocialResult {
        if (!nonces.consume(identity.nonce)) fail(SocialErrorCode.INVALID_TOKEN)
        updatePicture(userId, identity)
        return authenticated(userId)
    }

    private fun updatePicture(userId: Long, identity: VerifiedIdentity) {
        val picture = PicturePolicy.accepted(identity.picture) ?: return
        val stored = userRepository.findUser(userId).profilePic
        if (stored != picture && PicturePolicy.mayReplace(stored)) userRepository.updateProfilePic(userId, picture)
    }

    private fun authenticated(userId: Long) =
        SocialResult(SocialStatus.AUTHENTICATED, token = jwtTokenUtil.generateToken(userService.findUser(userId)))

    private fun fail(code: SocialErrorCode): Nothing = throw SocialException(code)
}
