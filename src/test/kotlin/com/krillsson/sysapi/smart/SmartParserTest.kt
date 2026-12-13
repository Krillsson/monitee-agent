package com.krillsson.sysapi.smart

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SmartParserTest {

    private val parser = SmartParser(mockk())

    @Test
    fun `treats a drive that reports a rotation rate as a hard disk even with attribute 231`() {
        // Given
        val output = smartctlOutput(rotationRate = 7200, attributes = ULTRASTAR_HDD_ATTRIBUTES)

        // When
        val data = parser.parse("/dev/sda", output)

        // Then
        data.shouldBeInstanceOf<SmartData.Hdd>()
    }

    @Test
    fun `treats a drive that reports a rotation rate of zero as an SSD`() {
        // Given
        val output = smartctlOutput(rotationRate = 0, attributes = SAMSUNG_PM883_ATTRIBUTES)

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>()
    }

    @Test
    fun `recognises a hard disk by its spin attributes when the rotation rate is missing`() {
        // Given
        val output = smartctlOutput(rotationRate = null, attributes = ULTRASTAR_HDD_ATTRIBUTES)

        // When
        val data = parser.parse("/dev/sda", output)

        // Then
        data.shouldBeInstanceOf<SmartData.Hdd>()
    }

    @Test
    fun `recognises an SSD by its wear attributes when the rotation rate is missing`() {
        // Given
        val output = smartctlOutput(rotationRate = null, attributes = SAMSUNG_PM883_ATTRIBUTES)

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>()
    }

    @Test
    fun `reads the life used from Wear_Leveling_Count and not from Samsung's Exception_Mode_Status`() {
        // Given
        val output = smartctlOutput(rotationRate = 0, attributes = SAMSUNG_PM883_ATTRIBUTES)

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>().percentageUsed shouldBe 1
    }

    @ParameterizedTest
    @CsvSource(
        "231, SSD_Life_Left, 100, 0",
        "231, SSD_Life_Left, 3, 97",
        "202, Percent_Lifetime_Remain, 88, 12",
        "233, Media_Wearout_Indicator, 97, 3",
        "169, Remaining_Lifetime_Perc, 75, 25",
        "177, Wear_Leveling_Count, 99, 1",
        "177, Wear_Leveling_Count, 0, 100"
    )
    fun `turns the normalized remaining life into the percentage used`(id: Int, name: String, normalized: Int, expected: Int) {
        // Given
        val output = smartctlOutput(rotationRate = 0, attributes = listOf(Attribute(id, name, normalized, 0)))

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>().percentageUsed shouldBe expected
    }

    @Test
    fun `prefers a dedicated life attribute over the wear leveling count`() {
        // Given
        val attributes = listOf(
            Attribute(177, "Wear_Leveling_Count", 99, 1),
            Attribute(231, "SSD_Life_Left", 90, 90)
        )
        val output = smartctlOutput(rotationRate = 0, attributes = attributes)

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>().percentageUsed shouldBe 10
    }

    @ParameterizedTest
    @CsvSource(
        "202, Exception_Mode_Status",
        "202, Data_Address_Mark_Errs",
        "230, Head_Amplitude",
        "231, Temperature_Celsius"
    )
    fun `leaves the percentage used empty when no attribute reports remaining life`(id: Int, name: String) {
        // Given
        val output = smartctlOutput(rotationRate = 0, attributes = listOf(Attribute(id, name, 100, 0)))

        // When
        val data = parser.parse("/dev/sdb", output)

        // Then
        data.shouldBeInstanceOf<SmartData.SataSsd>().percentageUsed shouldBe null
    }

    @Test
    fun `keeps reading NVMe drives from the health information log`() {
        // Given
        val output = nvmeSmartctlOutput(percentageUsed = 4)

        // When
        val data = parser.parse("/dev/nvme0", output)

        // Then
        data.shouldBeInstanceOf<SmartData.Nvme>().percentageUsed shouldBe 4
    }

    @Test
    fun `reports a new SSD as healthy`() {
        // Given
        val output = smartctlOutput(rotationRate = 0, attributes = SAMSUNG_PM883_ATTRIBUTES)
        val data = parser.parse("/dev/sdb", output).shouldBeInstanceOf<SmartData.SataSsd>()

        // When
        val health = SimpleSsdHealthAnalyzer().analyze(data)

        // Then
        health.status shouldBe HealthStatus.HEALTHY
    }
}
