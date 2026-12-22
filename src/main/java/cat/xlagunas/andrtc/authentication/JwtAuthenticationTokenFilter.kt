package cat.xlagunas.andrtc.authentication

import org.apache.commons.logging.LogFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.web.filter.OncePerRequestFilter
import com.google.common.cache.Cache
import com.google.common.cache.CacheBuilder
import org.springframework.security.core.userdetails.UserDetails
import java.io.IOException
import java.util.concurrent.TimeUnit
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse

class JwtAuthenticationTokenFilter : OncePerRequestFilter() {

    private val filterLogger = LogFactory.getLog(this.javaClass)

    @Autowired
    @Qualifier("provideUserService")
    private lateinit var userDetailsService: UserDetailsService

    @Autowired
    private lateinit var jwtTokenUtil: JwtTokenUtil

    @Value("\${jwt.header}")
    private lateinit var tokenHeader: String

    @Value("\${jwt.user-cache-ttl-seconds:30}")
    private var userCacheTtlSeconds: Long = 30

    // Avoids one SELECT on USER per authenticated request. A password change is picked up
    // by validateToken once the entry expires (at most userCacheTtlSeconds later).
    private val userCache: Cache<String, UserDetails> by lazy {
        CacheBuilder.newBuilder()
            .expireAfterWrite(userCacheTtlSeconds, TimeUnit.SECONDS)
            .maximumSize(10_000)
            .build()
    }

    // Null when the user of a valid token no longer exists: the request goes on unauthenticated.
    private fun loadUser(username: String): UserDetails? =
        userCache.getIfPresent(username)
            ?: try {
                userDetailsService.loadUserByUsername(username).also { userCache.put(username, it) }
            } catch (e: UsernameNotFoundException) {
                null
            }

    @Throws(ServletException::class, IOException::class)
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain
    ) {
        var authToken: String? = request.getHeader(this.tokenHeader)
        if (authToken != null && authToken.startsWith(BEARER_KEY)) {
            authToken = authToken.substring(7)
        }
        val username = jwtTokenUtil.getUsernameFromToken(authToken)

        filterLogger.debug("checking authentication for user $username")

        if (username != null && SecurityContextHolder.getContext().authentication == null) {
            val userDetails = loadUser(username)

            if (userDetails != null && jwtTokenUtil.validateToken(authToken, userDetails)) {
                val authentication = UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.authorities
                )
                authentication.details = WebAuthenticationDetailsSource().buildDetails(request)
                filterLogger.debug("authenticated user $username, setting security context")
                SecurityContextHolder.getContext().authentication = authentication
            }
        }

        chain.doFilter(request, response)
    }

    companion object {
        private const val BEARER_KEY = "Bearer "
    }
}
