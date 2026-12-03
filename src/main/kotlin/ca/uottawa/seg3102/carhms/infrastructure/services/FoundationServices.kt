package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.usecases.HmsAuthentication
import ca.uottawa.seg3102.carhms.application.usecases.HmsEmailGateway
import ca.uottawa.seg3102.carhms.application.usecases.HmsRole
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
    @ConditionalOnMissingBean(HmsAuthentication::class)
    fun foundationAuthentication(passwordEncoder: PasswordEncoder): HmsAuthentication = object : HmsAuthentication {
        override fun authenticatedEmail(): String? = null
        override fun roles(email: String): Set<HmsRole> = emptySet()
        override fun preparePassword(email: String, password: String): String {
            require(password.length >= 12) { "Le mot de passe doit contenir au moins 12 caractères" }
            require(password.toByteArray(Charsets.UTF_8).size <= 72) { "Le mot de passe dépasse la limite de 72 octets" }
            return passwordEncoder.encode(password)
        }
    }

    @Bean
    @ConditionalOnMissingBean(HmsEmailGateway::class)
    fun unavailableEmail(): HmsEmailGateway = object : HmsEmailGateway {
        private val logger = LoggerFactory.getLogger(FoundationServices::class.java)
        override fun send(recipient: String, subject: String, body: String) {
            logger.warn("Adaptateur courriel indisponible pendant la phase 1 de CAR-HMS")
        }
    }

    @Bean
    @ConditionalOnMissingBean(HmsWeatherGateway::class)
    fun unavailableWeather(): HmsWeatherGateway = object : HmsWeatherGateway {
        override fun forecast(trailId: String, date: LocalDate): String? = null
    }
}
