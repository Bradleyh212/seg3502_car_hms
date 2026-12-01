package ca.uottawa.seg3102.carhms.application.dtos.queries

/** Registration includes a password; profile, credentials and invitation consumption are atomic. */
data class RegisterHikerRequest(
    val email: String,
    val password: String,
    val invitationCode: String,
    val details: HikerDetails,
    val liabilityWaiverAccepted: Boolean,
    val legalGuardianName: String? = null,
)
