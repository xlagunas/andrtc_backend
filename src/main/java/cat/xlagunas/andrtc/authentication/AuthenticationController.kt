package cat.xlagunas.andrtc.authentication

import cat.xlagunas.andrtc.user.UserDto
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RestController
import jakarta.servlet.http.HttpServletRequest

@RestController
class AuthenticationController {

    @Value("\${jwt.header}")
    private lateinit var tokenHeader: String

    @Autowired
    private lateinit var authenticationManager: AuthenticationManager

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired
    private lateinit var userDetailsService: UserDetailsService

    // The Android client calls these routes with a trailing slash ("/auth/", "/refresh/"); Spring 6
    // no longer ignores it, so both spellings are mapped explicitly.
    @RequestMapping(
        value = ["\${jwt.route.authentication.path}", "\${jwt.route.authentication.path}/"],
        method = [RequestMethod.POST]
    )
    @Throws(AuthenticationException::class)
    fun createAuthenticationToken(@RequestBody authenticationRequest: UserDto): ResponseEntity<TokenDto> {
        val authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken(
                authenticationRequest.username,
                authenticationRequest.password
            )
        )
        SecurityContextHolder.getContext().authentication = authentication

        val userDetails = userDetailsService.loadUserByUsername(authenticationRequest.username)
        val token = jwtTokenUtil.generateToken(userDetails)

        return ResponseEntity.ok(TokenDto(token))
    }

    @RequestMapping(
        value = ["\${jwt.route.authentication.refresh}", "\${jwt.route.authentication.refresh}/"],
        method = [RequestMethod.GET]
    )
    fun refreshAndGetAuthenticationToken(request: HttpServletRequest): ResponseEntity<TokenDto> {
        val token = request.getHeader(tokenHeader)
        val refreshedToken = jwtTokenUtil.refreshToken(token) ?: throw BadCredentialsException("Invalid token")
        return ResponseEntity.ok(TokenDto(refreshedToken))
    }
}
