package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.usecases.*
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration(proxyBeanMethods = false)
internal class UseCaseConfiguration {
    @Bean
    fun clock(): Clock = Clock.system(CAR_HMS_BUSINESS_ZONE)

    @Bean
    fun webQueries(repository: HmsRepository, directory: HikerDirectory, auth: HmsAuthentication, clock: Clock): WebQueries =
        WebQueries(repository, directory, auth, clock)

    @Bean
    fun hmsEvents(publisher: ApplicationEventPublisher): HmsEventPublisher = object : HmsEventPublisher {
        override fun publish(event: HmsEvent) = publisher.publishEvent(event)
    }

    @Bean
    fun browseHikes(repository: HmsRepository, auth: HmsAuthentication): BrowseHikes =
        BrowseHikesHandler(repository, auth)

    @Bean
    fun registerHiker(repository: HmsRepository, auth: HmsAuthentication, clock: Clock): RegisterHiker =
        RegisterHikerHandler(repository, auth, clock)

    @Bean
    fun updateHiker(repository: HmsRepository, auth: HmsAuthentication, events: HmsEventPublisher): UpdateHiker =
        UpdateHikerHandler(repository, auth, events)

    @Bean
    fun createHike(
        repository: HmsRepository, auth: HmsAuthentication, events: HmsEventPublisher, clock: Clock,
    ): CreateHike = CreateHikeHandler(repository, auth, events, clock)

    @Bean
    fun signUpForHike(
        repository: HmsRepository, auth: HmsAuthentication, email: HmsEmailGateway, events: HmsEventPublisher, clock: Clock,
    ): SignUpForHike = SignUpForHikeHandler(repository, auth, email, events, clock)

    @Bean
    fun cancelSignUp(
        repository: HmsRepository, auth: HmsAuthentication, email: HmsEmailGateway, events: HmsEventPublisher, clock: Clock,
    ): CancelSignUp = CancelSignUpHandler(repository, auth, email, events, clock)

    @Bean
    fun cancelHike(
        repository: HmsRepository, auth: HmsAuthentication, email: HmsEmailGateway, events: HmsEventPublisher, clock: Clock,
    ): CancelHike = CancelHikeHandler(repository, auth, email, events, clock)

    @Bean
    fun closeHike(repository: HmsRepository, auth: HmsAuthentication, events: HmsEventPublisher, clock: Clock): CloseHike =
        CloseHikeHandler(repository, auth, events, clock)

    @Bean
    fun sendHikeReminder(
        repository: HmsRepository, auth: HmsAuthentication, email: HmsEmailGateway, weather: HmsWeatherGateway, clock: Clock,
    ): SendHikeReminder = SendHikeReminderHandler(repository, auth, email, weather, clock)
}
