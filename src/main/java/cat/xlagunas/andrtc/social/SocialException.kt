package cat.xlagunas.andrtc.social

import org.springframework.http.HttpStatus

enum class SocialErrorCode(val status: HttpStatus) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    UNSUPPORTED_PROVIDER(HttpStatus.BAD_REQUEST),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN),
    USERNAME_TAKEN(HttpStatus.CONFLICT),
    EMAIL_IN_USE(HttpStatus.CONFLICT),
    IDENTITY_IN_USE(HttpStatus.CONFLICT),
    ALREADY_LINKED(HttpStatus.CONFLICT),
    PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE)
}

class SocialException(val code: SocialErrorCode, val suggestion: Suggestion? = null) : RuntimeException(code.name)
