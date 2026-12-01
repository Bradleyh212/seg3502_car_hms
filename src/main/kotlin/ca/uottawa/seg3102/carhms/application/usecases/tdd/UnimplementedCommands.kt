package ca.uottawa.seg3102.carhms.application.usecases.tdd

import ca.uottawa.seg3102.carhms.application.dtos.queries.BrowseHikesRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelSignUpRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.CreateHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.GetHikerForUpdateRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.ListMyRegistrationsRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterHikerRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterOrganizerCertificationRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.SendHikeReminderRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.SignUpForHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.UpdateHikerProfileRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.UpdateMembershipStatusRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.HikerForUpdate
import ca.uottawa.seg3102.carhms.application.dtos.results.HikeSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.RegistrationSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.SignUpResult
import ca.uottawa.seg3102.carhms.application.usecases.BrowseHikes
import ca.uottawa.seg3102.carhms.application.usecases.CancelHike
import ca.uottawa.seg3102.carhms.application.usecases.CancelSignUp
import ca.uottawa.seg3102.carhms.application.usecases.CloseHike
import ca.uottawa.seg3102.carhms.application.usecases.CreateHike
import ca.uottawa.seg3102.carhms.application.usecases.RegisterHiker
import ca.uottawa.seg3102.carhms.application.usecases.SendHikeReminder
import ca.uottawa.seg3102.carhms.application.usecases.SignUpForHike
import ca.uottawa.seg3102.carhms.application.usecases.UpdateHiker
import java.util.UUID

/** Red-phase implementations: every contract reaches an intentionally missing command. */
class UnimplementedCommands :
    BrowseHikes,
    RegisterHiker,
    SignUpForHike,
    CancelSignUp,
    UpdateHiker,
    CloseHike,
    SendHikeReminder,
    CreateHike,
    CancelHike {

    override fun browseHikes(request: BrowseHikesRequest): List<HikeSummary> = TODO()
    override fun registerHiker(request: RegisterHikerRequest): Unit = TODO()
    override fun signUpForHike(request: SignUpForHikeRequest): SignUpResult = TODO()
    override fun listMyRegistrations(request: ListMyRegistrationsRequest): List<RegistrationSummary> = TODO()
    override fun cancelSignUp(request: CancelSignUpRequest): Unit = TODO()
    override fun getHikerForUpdate(request: GetHikerForUpdateRequest): HikerForUpdate = TODO()
    override fun updateHikerProfile(request: UpdateHikerProfileRequest): Unit = TODO()
    override fun updateMembershipStatus(request: UpdateMembershipStatusRequest): Unit = TODO()
    override fun registerOrganizerCertification(request: RegisterOrganizerCertificationRequest): Unit = TODO()
    override fun closeHike(request: CloseHikeRequest): Unit = TODO()
    override fun sendHikeReminder(request: SendHikeReminderRequest): Unit = TODO()
    override fun createHike(request: CreateHikeRequest): UUID = TODO()
    override fun cancelHike(request: CancelHikeRequest): Unit = TODO()
}
