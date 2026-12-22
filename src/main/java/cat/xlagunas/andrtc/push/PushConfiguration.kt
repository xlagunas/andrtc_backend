package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.token.TokenService
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import retrofit2.Retrofit
import retrofit2.converter.jackson.JacksonConverterFactory
import java.io.IOException

@Configuration
class PushConfiguration {

    @Bean
    fun providePushNotificationService(
        @Value("\${firebase.push.url}") baseUrl: String,
        @Value("\${firebase.push.credentials:}") credentialsFile: String,
        tokenService: TokenService
    ): PushNotificationService {
        val account = FirebaseAccount.load(credentialsFile) ?: return DisabledPushNotificationService()
        val objectMapper = ObjectMapper().registerModules(KotlinModule.Builder().build())
        val repository = Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(JacksonConverterFactory.create(objectMapper))
            .client(OkHttpClient.Builder().addInterceptor(authentication(account)).build())
            .build()
            .create(PushNotificationRepository::class.java)
        return PushNotificationServiceImpl(repository, tokenService, account.projectId, objectMapper)
    }

    private fun authentication(account: FirebaseAccount) = Interceptor { chain ->
        val accessToken = try {
            account.accessToken()
        } catch (e: RuntimeException) {
            // OkHttp only reports IOExceptions to the caller of an asynchronous request
            throw IOException("Could not get an access token", e)
        }
        chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $accessToken").build())
    }
}
