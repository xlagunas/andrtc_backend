package cat.xlagunas.andrtc

import cat.xlagunas.andrtc.call.CallRepository
import cat.xlagunas.andrtc.call.CallRepositoryImpl
import cat.xlagunas.andrtc.call.CallService
import cat.xlagunas.andrtc.call.CallServiceImpl
import cat.xlagunas.andrtc.call.ConferenceRowMapper
import cat.xlagunas.andrtc.push.PushNotificationRepository
import cat.xlagunas.andrtc.push.PushNotificationService
import cat.xlagunas.andrtc.push.PushNotificationServiceImpl
import cat.xlagunas.andrtc.roster.RosterRepository
import cat.xlagunas.andrtc.roster.RosterRepositoryImpl
import cat.xlagunas.andrtc.roster.RosterRowMapper
import cat.xlagunas.andrtc.roster.RosterService
import cat.xlagunas.andrtc.roster.RosterServiceImpl
import cat.xlagunas.andrtc.token.TokenRepository
import cat.xlagunas.andrtc.token.TokenRepositoryImpl
import cat.xlagunas.andrtc.token.TokenService
import cat.xlagunas.andrtc.token.TokenServiceImpl
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import retrofit2.Retrofit
import retrofit2.converter.jackson.JacksonConverterFactory

@SpringBootApplication
@EnableWebMvc
class AndrtcApplication {

    @Autowired
    lateinit var jdbcTemplate: NamedParameterJdbcTemplate

    @Value("\${firebase.push.url}")
    lateinit var baseUrl: String

    @Value("\${firebase.push.authentication}")
    lateinit var firebaseKeyword: String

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

    @Bean
    fun providePushNotificationService(
        pushNotificationRepository: PushNotificationRepository,
        tokenRepository: TokenRepository
    ): PushNotificationService =
        PushNotificationServiceImpl(pushNotificationRepository)

    @Bean
    fun provideOkClient(interceptor: Interceptor): OkHttpClient {
        val builder = OkHttpClient.Builder()
        builder.interceptors().add(interceptor)
        val httpLoggingInterceptor = HttpLoggingInterceptor()
        httpLoggingInterceptor.level = HttpLoggingInterceptor.Level.BODY
        builder.interceptors().add(httpLoggingInterceptor)
        return builder.build()
    }

    @Bean
    fun providePushRepository(client: OkHttpClient): PushNotificationRepository {
        val objectMapper = ObjectMapper().registerModules(KotlinModule.Builder().build())
        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(JacksonConverterFactory.create(objectMapper))
            .client(client)
            .build()

        return retrofit.create(PushNotificationRepository::class.java)
    }

    @Bean
    fun provideAuthenticationInterceptor(): Interceptor = Interceptor { chain ->
        val requestBuilder = chain.request().newBuilder()
        requestBuilder
            .header("Content-Type", "application/json")
            .header("Authorization", firebaseKeyword)
        chain.proceed(requestBuilder.build())
    }

    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            SpringApplication.run(AndrtcApplication::class.java, *args)
        }
    }
}
