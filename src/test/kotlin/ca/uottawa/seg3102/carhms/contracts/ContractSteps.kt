package ca.uottawa.seg3102.carhms.contracts

import io.cucumber.datatable.DataTable
import io.cucumber.java.Before
import io.cucumber.java.Scenario
import io.cucumber.java.en.Given

internal class ContractSteps(private val world: ContractWorld) {
    @Before
    fun prepare(scenario: Scenario) = world.start(scenario)

    // Cucumber matches step text independently of Given/When/Then keywords; the index
    // reads the source scenario to keep each broad binding in the correct phase.
    @Given("^((?!l’organisateur soumet sa propre identité et les informations suivantes$).+)$")
    fun bindContractStep(text: String) = world.acceptStep(text)

    @Given("^(l’organisateur soumet sa propre identité et les informations suivantes)$")
    fun bindCreateHikeTable(text: String, table: DataTable) = world.acceptStep(text, table)
}
