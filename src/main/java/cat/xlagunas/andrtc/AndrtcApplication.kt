package cat.xlagunas.andrtc

import cat.xlagunas.andrtc.call.CallRepository
import cat.xlagunas.andrtc.call.CallRepositoryImpl
import cat.xlagunas.andrtc.call.CallService
import cat.xlagunas.andrtc.call.CallServiceImpl
import cat.xlagunas.andrtc.call.ConferenceRowMapper
import cat.xlagunas.andrtc.roster.RosterRepository
import cat.xlagunas.andrtc.roster.RosterRepositoryImpl
import cat.xlagunas.andrtc.roster.RosterRowMapper
import cat.xlagunas.andrtc.roster.RosterService
import cat.xlagunas.andrtc.roster.RosterServiceImpl
import cat.xlagunas.andrtc.token.TokenRepository
import cat.xlagunas.andrtc.token.TokenRepositoryImpl
import cat.xlagunas.andrtc.token.TokenService
import cat.xlagunas.andrtc.token.TokenServiceImpl
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.web.servlet.config.annotation.EnableWebMvc

@SpringBootApplication
@EnableWebMvc
class AndrtcApplication {

    @Autowired
    lateinit var jdbcTemplate: NamedParameterJdbcTemplate

    @Bean
    fun provideRosterService(rosterRepository: RosterRepository): RosterService =
        RosterServiceImpl(rosterRepository)

    @Bean
    fun provideRosterRepository(template: NamedParameterJdbcTemplate): RosterRepository =
        RosterRepositoryImpl(template, RosterRowMapper())

    @Bean
    fun provideCallRepository(template: NamedParameterJdbcTemplate): CallRepository =
        CallRepositoryImpl(template, ConferenceRowMapper())

    @Bean
    fun provideTokenRepository(template: NamedParameterJdbcTemplate): TokenRepository =
        TokenRepositoryImpl(template)

    @Bean
    fun provideTokenService(tokenRepository: TokenRepository): TokenService =
        TokenServiceImpl(tokenRepository)

    @Bean
    fun provideCallService(callRepository: CallRepository): CallService =
        CallServiceImpl(callRepository)

    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            SpringApplication.run(AndrtcApplication::class.java, *args)
        }
    }
}
