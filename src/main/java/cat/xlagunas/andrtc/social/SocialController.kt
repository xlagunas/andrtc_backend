package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.common.AuthenticationUtils
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** `/auth/...` is public. Errors are written here: `sendError` would replace the body with the generic one. */
@RestController
class SocialController(
    private val socialService: SocialService,
    private val nonces: NonceService
) {

    @PostMapping("/auth/social/nonce")
    fun nonce() = NonceDto(nonces.issue())

    @PostMapping("/auth/social")
    fun login(@RequestBody request: SocialRequest): SocialResult = socialService.login(request)

    @PostMapping("/auth/social/register")
    fun register(@RequestBody request: SocialRegistration): SocialResult = socialService.register(request)

    @PostMapping("/user/identities")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun link(principal: UsernamePasswordAuthenticationToken, @RequestBody request: SocialRequest) {
        socialService.link(AuthenticationUtils.getPrincipalId(principal), request)
    }

    @ExceptionHandler(SocialException::class)
    fun refused(e: SocialException): ResponseEntity<SocialErrorDto> = error(e.code, e.suggestion)

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable(): ResponseEntity<SocialErrorDto> = error(SocialErrorCode.INVALID_REQUEST)

    private fun error(code: SocialErrorCode, suggestion: Suggestion? = null): ResponseEntity<SocialErrorDto> =
        ResponseEntity.status(code.status).body(SocialErrorDto(code, suggestion))
}
