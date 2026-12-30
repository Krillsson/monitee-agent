package com.krillsson.sysapi.bash

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.time.Duration.Companion.seconds

class UpscTest {

    @AfterEach
    fun tearDown() {
        unmockkObject(Bash)
    }

    @ParameterizedTest
    @ValueSource(strings = ["a;b", "a' ; b ; '", "\$(b)", "a | b", "-L"])
    fun `keeps a device name from the server in a single argument`(name: String) {
        // When
        val command = Upsc.queryCommand(name, "localhost", 3493)

        // Then
        command shouldBe listOf("upsc", "$name@localhost:3493")
    }

    @Test
    fun `lists devices on the configured host and port`() {
        // When
        val command = Upsc.listCommand("nas.local", 3493)

        // Then
        command shouldBe listOf("upsc", "-L", "nas.local:3493")
    }

    @Test
    fun `leaves out the port when none is configured`() {
        // When
        val command = Upsc.queryCommand("ups", "nas.local", null)

        // Then
        command shouldBe listOf("upsc", "ups@nas.local")
    }

    @Test
    fun `drops devices whose name the server sent is not a NUT name`() {
        // Given
        val output = """
            ups: APC Back-UPS
            a;b: Not a NUT name
            eaton-5p: Eaton 5P
        """.trimIndent()

        // When
        val devices = Upsc.parseDeviceList(output)

        // Then
        devices.map { it.name } shouldBe listOf("ups", "eaton-5p")
        devices.first().description shouldBe "APC Back-UPS"
    }

    @ParameterizedTest
    @CsvSource("10,10", "10.0,10", "10.4,10", "10.5,11", "0.0,0", "NaN,", "n/a,")
    fun `reads the load as a whole percentage`(reported: String, expected: Int?) {
        // When
        val output = Upsc().parse(mapOf("ups.load" to reported))

        // Then
        output.ups.loadPercent shouldBe expected
    }

    @Test
    fun `reads power, charge and durations reported with decimals`() {
        // Given
        val raw = mapOf(
            "ups.power" to "35.0",
            "ups.power.nominal" to "350.0",
            "ups.realpower" to "21.0",
            "battery.charge" to "100.0",
            "battery.runtime" to "1380.0"
        )

        // When
        val output = Upsc().parse(raw)

        // Then
        output.ups.powerLoadVA shouldBe 35
        output.ups.powerNominalVA shouldBe 350
        output.ups.realPowerLoadWatts shouldBe 21
        output.battery.chargePercent shouldBe 100
        output.battery.runtime shouldBe 1380.seconds
    }

    @Test
    fun `lists no devices when the server cannot be reached`() {
        // Given
        mockkObject(Bash)
        every { Bash.executeToOutput(any(), any()) } returns
            Result.success(Bash.Output(stdout = "", stderr = "Error: Connection failure: Connection refused"))

        // When
        val devices = Upsc().upsDevices("localhost", 3493).devices

        // Then
        devices shouldBe emptyList()
    }
}
