package cat.xlagunas.andrtc.call

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class IceServerConfig {

    @Bean
    fun iceServerService(
        @Value("\${turn.host}") host: String,
        @Value("\${turn.secret}") secret: String
    ) = IceServerService(host, secret)
}
