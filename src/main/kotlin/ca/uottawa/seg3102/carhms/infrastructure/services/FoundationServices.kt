package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.usecases.HmsEmailGateway
import ca.uottawa.seg3102.carhms.application.usecases.HmsWeatherGateway
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.password.DelegatingPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.LocalDate

@Configuration(proxyBeanMethods = false)
internal class FoundationServices {
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder::class)
    fun hmsPasswordEncoder(): PasswordEncoder = DelegatingPasswordEncoder(
        "bcrypt",
        mapOf("bcrypt" to BCryptPasswordEncoder()),
    )

    @Bean
    @ConditionalOnMissingBean(HmsEmailGateway::class)
    fun unavailableEmail(): HmsEmailGateway = object : HmsEmailGateway {
        private val logger = LoggerFactory.getLogger(FoundationServices::class.java)
        override fun send(recipient: String, subject: String, body: String) {
            logger.warn("Adaptateur courriel indisponible pendant la phase 2 de CAR-HMS")
        }
    }

    @Bean
    @ConditionalOnMissingBean(HmsWeatherGateway::class)
    fun unavailableWeather(): HmsWeatherGateway = object : HmsWeatherGateway {
        override fun forecast(trailId: String, date: LocalDate): String? = null
    }
}
