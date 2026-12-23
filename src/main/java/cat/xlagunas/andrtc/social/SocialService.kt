package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.user.ExistingUserException
import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserService
import org.springframework.dao.DuplicateKeyException
import org.springframework.transaction.support.TransactionTemplate

/** Logs in with an ID token from an outside provider. Accounts are never matched by email. */
class SocialService(
    private val verifiers: Map<String, IdTokenVerifier>,
    private val nonces: NonceService,
    private val identities: IdentityRepository,
    private val usernames: UsernameProposer,
    private val userRepository: UserRepository,
    private val userService: UserService,
    private val jwtTokenUtil: JwtTokenUtil,
    private val transactions: TransactionTemplate
) {

    fun login(request: SocialRequest): SocialResult {
        val identity = verified(request.provider, request.idToken)
        val emailTaken = isEmailTaken(identity)
        identities.findUserId(identity.provider, identity.subject)?.let { return startSession(it, identity) }

        val email = newUserEmail(identity, emailTaken)
        return SocialResult(
            SocialStatus.REGISTRATION_REQUIRED,
            suggestion = suggestion(email, identity.firstName, identity.lastName, email, identity)
        )
    }

    fun register(request: SocialRegistration): SocialResult {
        val username = column(request.username)
        val firstname = column(request.firstname)
        val lastname = column(request.lastname)
        if (username.isEmpty() || firstname.isEmpty()) fail(SocialErrorCode.INVALID_REQUEST)

        val identity = verified(request.provider, request.idToken)
        val emailTaken = isEmailTaken(identity)
        // A retry after a lost response: the account is already there.
        identities.findUserId(identity.provider, identity.subject)?.let { return startSession(it, identity) }

        val email = newUserEmail(identity, emailTaken)
        val user = User(
            username = username,
            firstname = firstname,
            lastname = lastname,
            email = email,
            profilePic = PicturePolicy.accepted(identity.picture),
            password = null,
            modifiedDate = null,
            socialLogin = true
        )
        val userId = try {
            createUser(user, identity)
        } catch (e: DuplicateKeyException) {
            // Outside the transaction, so that it sees the row that won.
            return resolveConflict(user, identity)
        }
        return authenticated(userId)
    }

    /** Adds the outside account to a user who has already proved, with a session, that the account is theirs. */
    fun link(userId: Long, request: SocialRequest) {
        val identity = verified(request.provider, request.idToken)
        if (isLinked(userId, identity)) {
            spend(identity)
        } else {
            try {
                transactions.executeWithoutResult {
                    // First, so that two links of the same user wait for each other instead of deadlocking.
                    userRepository.enableSocialLogin(userId)
                    identities.insert(userId, identity.provider, identity.subject)
                    spend(identity)
                }
            } catch (e: DuplicateKeyException) {
                // Somebody else inserted first: outside the transaction, look at what they left.
                if (!isLinked(userId, identity)) throw e
                spend(identity)
            }
        }
        updatePicture(userId, identity)
    }

    /** False when it can be linked. Throws when it never can. */
    private fun isLinked(userId: Long, identity: VerifiedIdentity): Boolean {
        val owner = identities.findUserId(identity.provider, identity.subject)
        if (owner == userId) return true
        if (owner != null) fail(SocialErrorCode.IDENTITY_IN_USE)
        // Another request may have linked this same account since the line above.
        val linked = identities.findSubject(userId, identity.provider)
        if (linked != null && linked != identity.subject) fail(SocialErrorCode.ALREADY_LINKED)
        return linked != null
    }

    /** A trimmed name, empty when it is missing. */
    private fun column(value: String?): String {
        val text = value.orEmpty().trim()
        if (text.length > MAX_LENGTH) fail(SocialErrorCode.INVALID_REQUEST)
        return text
    }

    /** The user, the identity and the spending of the nonce happen together or not at all. */
    private fun createUser(user: User, identity: VerifiedIdentity): Long =
        transactions.execute {
            // ExistingUserException is a plain Throwable; unwrap it or TransactionTemplate hides it.
            val id = try {
                userRepository.insertUser(user)
            } catch (e: ExistingUserException) {
                throw e.cause!!
            }
            identities.insert(id, identity.provider, identity.subject)
            spend(identity)
            id
        }!!

    /** Which unique index refused the registration. */
    private fun resolveConflict(user: User, identity: VerifiedIdentity): SocialResult {
        identities.findUserId(identity.provider, identity.subject)?.let { return startSession(it, identity) }
        if (userRepository.emailExists(user.email)) fail(SocialErrorCode.EMAIL_IN_USE)
        throw SocialException(
            SocialErrorCode.USERNAME_TAKEN,
            suggestion(user.username, user.firstname, user.lastname, user.email, identity)
        )
    }

    private fun suggestion(
        preferred: String,
        firstname: String?,
        lastname: String?,
        email: String,
        identity: VerifiedIdentity
    ) = Suggestion(
        username = usernames.propose(preferred, firstname, lastname),
        firstname = firstname,
        lastname = lastname,
        email = email,
        profilePic = PicturePolicy.accepted(identity.picture)
    )

    /** It does not spend the nonce: the token can be sent again until something succeeds with it. */
    private fun verified(provider: String?, idToken: String?): VerifiedIdentity {
        if (provider.isNullOrBlank() || idToken.isNullOrBlank()) fail(SocialErrorCode.INVALID_REQUEST)
        val verifier = verifiers[provider] ?: fail(SocialErrorCode.UNSUPPORTED_PROVIDER)
        val identity = verifier.verify(idToken)
        if (!nonces.isUsable(identity.nonce)) fail(SocialErrorCode.INVALID_TOKEN)
        return identity
    }

    /**
     * Ask before looking for the identity. Both are saved together, so when another request has just
     * registered this same person, whoever sees the email taken also finds the identity.
     */
    private fun isEmailTaken(identity: VerifiedIdentity) = identity.email?.let(userRepository::emailExists) ?: false

    /** The email of somebody without an account here, when it can be used to create one. */
    private fun newUserEmail(identity: VerifiedIdentity, emailTaken: Boolean): String {
        val email = identity.email
        if (email == null || !identity.emailVerified) fail(SocialErrorCode.EMAIL_NOT_VERIFIED)
        if (emailTaken) fail(SocialErrorCode.EMAIL_IN_USE)
        return email
    }

    private fun startSession(userId: Long, identity: VerifiedIdentity): SocialResult {
        spend(identity)
        updatePicture(userId, identity)
        return authenticated(userId)
    }

    private fun spend(identity: VerifiedIdentity) {
        if (!nonces.consume(identity.nonce)) fail(SocialErrorCode.INVALID_TOKEN)
    }

    private fun updatePicture(userId: Long, identity: VerifiedIdentity) {
        val picture = PicturePolicy.accepted(identity.picture) ?: return
        val stored = userRepository.findUser(userId).profilePic
        if (stored != picture && PicturePolicy.mayReplace(stored)) userRepository.updateProfilePic(userId, picture)
    }

    private fun authenticated(userId: Long) =
        SocialResult(SocialStatus.AUTHENTICATED, token = jwtTokenUtil.generateToken(userService.findUser(userId)))

    private fun fail(code: SocialErrorCode): Nothing = throw SocialException(code)

    private companion object {
        const val MAX_LENGTH = 255
    }
}
