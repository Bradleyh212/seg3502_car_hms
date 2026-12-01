package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterHikerRequest

/** Application boundary for the RegisterHiker use case (CAR-Req-01, section 3.2). */
interface RegisterHiker {
    /**
     * Registers a unique email with a password, invitation code, and accepted waiver.
     * A minor requires guardian acceptance and a recorded guardian name. Successful
     * registration creates an active membership; profile, credentials, and invitation
     * consumption are committed in one transaction.
     */
    fun registerHiker(request: RegisterHikerRequest)
}
