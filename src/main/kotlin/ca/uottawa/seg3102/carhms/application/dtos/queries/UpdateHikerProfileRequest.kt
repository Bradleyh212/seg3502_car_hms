package ca.uottawa.seg3102.carhms.application.dtos.queries

/** An authenticated hiker updates their own profile or an authorized administrator updates the target. */
data class UpdateHikerProfileRequest(
    val actorEmail: String,
    val hikerEmail: String,
    val details: HikerDetails,
)
