package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserService
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate

@Configuration
class SocialConfig {

    // JwtTokenUtil is asked for so that its check of the secret runs first, with its clear message.
    @Bean
    fun nonceService(@Value("\${jwt.secret}") secret: String, jwtTokenUtil: JwtTokenUtil) = NonceService(secret)

    @Bean
    fun identityRepository(jdbcTemplate: JdbcTemplate) = IdentityRepository(jdbcTemplate)

    @Bean
    fun socialService(
        @Value("\${social.google.client-ids}") clientIds: List<String>,
        @Value("\${social.google.jwk-set-uri}") jwkSetUri: String,
        nonceService: NonceService,
        identityRepository: IdentityRepository,
        userRepository: UserRepository,
        userService: UserService,
        jwtTokenUtil: JwtTokenUtil,
        transactionTemplate: TransactionTemplate
    ): SocialService {
        val googleClientIds = clientIds.filter { it.isNotBlank() }
        val verifiers: Map<String, IdTokenVerifier> =
            if (googleClientIds.isEmpty()) emptyMap()
            else mapOf(GoogleIdTokenVerifier.PROVIDER to GoogleIdTokenVerifier(googleClientIds, jwkSetUri))
        return SocialService(
            verifiers, nonceService, identityRepository, UsernameProposer(userRepository),
            userRepository, userService, jwtTokenUtil, transactionTemplate
        )
    }
}
