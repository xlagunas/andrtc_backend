package cat.xlagunas.andrtc.social

import com.fasterxml.jackson.annotation.JsonInclude

/** Prefilled data for the registration form of a new user. */
data class Suggestion(
    val username: String?,
    val firstname: String?,
    val lastname: String?,
    val email: String,
    val profilePic: String?
)

data class SocialRequest(val provider: String?, val idToken: String?)

enum class SocialStatus { AUTHENTICATED, REGISTRATION_REQUIRED }

@JsonInclude(JsonInclude.Include.NON_NULL)
data class SocialResult(val status: SocialStatus, val token: String? = null, val suggestion: Suggestion? = null)

@JsonInclude(JsonInclude.Include.NON_NULL)
data class SocialErrorDto(val code: SocialErrorCode, val suggestion: Suggestion? = null)

data class NonceDto(val nonce: String)
