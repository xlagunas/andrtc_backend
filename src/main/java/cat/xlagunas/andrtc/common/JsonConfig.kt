package cat.xlagunas.andrtc.common

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.kotlinModule

/**
 * The JSON that installed apps understand: dates in milliseconds, and requests with nulls, unknown fields or
 * trailing text accepted. Jackson 3 changed some of those defaults, and its Jackson 2 defaults bring them back
 * but reject unknown fields, which therefore has to be disabled.
 */
fun appJsonMapper(): JsonMapper =
    JsonMapper.builderWithJackson2Defaults()
        .addModule(kotlinModule())
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build()

@Configuration
class JsonConfig : WebMvcConfigurer {

    @Bean
    fun jsonMapper(): JsonMapper = appJsonMapper()

    // With @EnableWebMvc, Spring MVC does not look for the bean.
    override fun configureMessageConverters(builder: HttpMessageConverters.ServerBuilder) {
        builder.withJsonConverter(JacksonJsonHttpMessageConverter(jsonMapper()))
    }
}
