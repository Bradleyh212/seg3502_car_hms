package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.usecases.*
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.net.URI
import java.security.Principal
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api")
internal class HikesController(
    private val browse: BrowseHikes,
    private val create: CreateHike,
    private val cancel: CancelHike,
    private val signUp: SignUpForHike,
    private val registrations: CancelSignUp,
    private val queries: WebQueries,
    private val authentication: HmsAuthentication,
) {
    @GetMapping("/hikes")
    fun openHikes(
        @RequestParam(required = false) trail: String?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?,
        @RequestParam(required = false) difficulty: TrailDifficulty?,
        @RequestParam(defaultValue = "false") personalized: Boolean,
    ): List<PublicHike> {
        val email = if (personalized) {
            val actor = authentication.authenticatedEmail() ?: throw AccessRejected()
            if (HmsRole.HIKER !in authentication.roles(actor)) throw AccessRejected()
            actor
        } else null
        return browse.browseHikes(BrowseHikesRequest(trail, date, difficulty, email)).map(::PublicHike)
    }

    @GetMapping("/hikes/available")
    fun available() = queries.availableHikes().map(::MemberHike)

    @GetMapping("/hikes/{id}")
    fun details(@PathVariable id: UUID) = MemberHike(queries.hikeDetails(id))

    @GetMapping("/manage/hikes")
    fun managed() = queries.managedHikes().map(::MemberHike)

    @PostMapping("/hikes")
    fun create(@RequestBody body: NewHikeBody, principal: Principal): ResponseEntity<Map<String, UUID>> {
        val id = create.createHike(CreateHikeRequest(
            principal.name, body.title.requiredText("titre", 160), body.description.requiredText("description", 4_000),
            body.trailId.requiredText("sentier", 160), body.startsAt, body.expectedDuration, body.registrationDeadline, body.capacity, body.meetingPoint?.point(),
        ))
        return ResponseEntity.created(URI.create("/api/hikes/$id")).body(mapOf("hikeId" to id))
    }

    @PostMapping("/hikes/{id}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@PathVariable id: UUID, @RequestBody body: CancelHikeBody, principal: Principal) =
        cancel.cancelHike(CancelHikeRequest(principal.name, id, body.reason.requiredText("motif", 1_000)))

    @PostMapping("/hikes/{id}/registration")
    @ResponseStatus(HttpStatus.CREATED)
    fun signUp(@PathVariable id: UUID, principal: Principal) =
        signUp.signUpForHike(SignUpForHikeRequest(principal.name, id))

    @DeleteMapping("/hikes/{id}/registration")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelRegistration(@PathVariable id: UUID, principal: Principal) =
        registrations.cancelSignUp(CancelSignUpRequest(principal.name, id))

    @GetMapping("/me/registrations")
    fun registrations(principal: Principal) = registrations.listMyRegistrations(ListMyRegistrationsRequest(principal.name))

    @GetMapping("/manage/trails")
    fun eligibleTrails(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate) =
        queries.eligibleTrails(date)

    @GetMapping("/manage/organizers")
    fun organizers(@RequestParam trailId: String, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate) =
        queries.eligibleOrganizers(trailId, date)
}
