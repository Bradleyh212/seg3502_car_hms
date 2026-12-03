package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.RegisterHiker
import ca.uottawa.seg3102.carhms.application.usecases.UpdateHiker
import ca.uottawa.seg3102.carhms.application.usecases.WebQueries
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.security.Principal
import java.time.LocalDate

@RestController
@RequestMapping("/api")
internal class HikersController(
    private val register: RegisterHiker,
    private val update: UpdateHiker,
    private val queries: WebQueries,
) {
    @PostMapping("/hikers")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@RequestBody body: HikerRegistrationBody) {
        val request = RegisterHikerRequest(
            body.email.requiredText("courriel", 254), body.password, body.invitationCode.requiredText("code d’invitation", 128),
            body.details.details(), body.liabilityWaiverAccepted,
            body.legalGuardianName?.trim()?.takeIf(String::isNotEmpty)?.requiredText("tuteur légal", 120),
        )
        try {
            register.registerHiker(request)
        } catch (rejection: CommandRejectedException) {
            // This public endpoint does not reveal which account or invitation records exist.
            throw InvalidPayload("Inscription refusée. Vérifiez les renseignements et le code d’invitation.")
        }
    }

    @GetMapping("/me/profile")
    fun getProfile(principal: Principal) = update.getHikerForUpdate(GetHikerForUpdateRequest(principal.name, principal.name))

    @PutMapping("/me/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun updateProfile(@RequestBody body: ProfileBody, principal: Principal) =
        update.updateHikerProfile(UpdateHikerProfileRequest(principal.name, principal.name, body.details()))

    @GetMapping("/admin/hikers")
    fun hikers() = queries.hikers()

    @GetMapping("/admin/hikers/{email}")
    fun hiker(@PathVariable email: String, principal: Principal) =
        update.getHikerForUpdate(GetHikerForUpdateRequest(principal.name, email))

    @PutMapping("/admin/hikers/{email}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun membership(@PathVariable email: String, @RequestBody body: MembershipBody, principal: Principal) =
        update.updateMembershipStatus(UpdateMembershipStatusRequest(principal.name, email, body.membershipStatus))

    @PutMapping("/admin/hikers/{email}/certification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun certification(@PathVariable email: String, @RequestBody body: CertificationBody, principal: Principal) =
        update.registerOrganizerCertification(RegisterOrganizerCertificationRequest(
            principal.name, email, body.certificateNumber.requiredText("certificat", 160),
            body.issuedOn, body.expiresOn, body.organizerLevel,
        ))

    @GetMapping("/admin/trails")
    fun reportTrails() = queries.reportTrails()

    @GetMapping("/admin/trail-usage")
    fun trailUsage(
        @RequestParam trailId: String,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate,
    ) = queries.trailUsage(trailId, from, to)
}
