package com.krillsson.sysapi.smart

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.krillsson.sysapi.bash.SmartCtl

data class Attribute(val id: Int, val name: String, val value: Int, val raw: Long)

val ULTRASTAR_HDD_ATTRIBUTES = listOf(
    Attribute(3, "Spin_Up_Time", 87, 233),
    Attribute(4, "Start_Stop_Count", 100, 19),
    Attribute(5, "Reallocated_Sector_Ct", 100, 0),
    Attribute(10, "Spin_Retry_Count", 100, 0),
    Attribute(194, "Temperature_Celsius", 46, 47),
    Attribute(231, "Temperature_Celsius", 100, 0)
)

val SAMSUNG_PM883_ATTRIBUTES = listOf(
    Attribute(5, "Reallocated_Sector_Ct", 100, 0),
    Attribute(177, "Wear_Leveling_Count", 99, 1),
    Attribute(179, "Used_Rsvd_Blk_Cnt_Tot", 100, 0),
    Attribute(202, "Exception_Mode_Status", 100, 0)
)

private val mapper = jacksonObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

fun smartctlOutput(rotationRate: Int?, attributes: List<Attribute>): SmartCtl.Output {
    val table = attributes.joinToString(",") { attribute ->
        """
        {
          "id": ${attribute.id},
          "name": "${attribute.name}",
          "value": ${attribute.value},
          "worst": ${attribute.value},
          "thresh": 0,
          "when_failed": "",
          "flags": {
            "value": 50,
            "string": "-O--CK ",
            "prefailure": false,
            "updated_online": true,
            "performance": false,
            "error_rate": false,
            "event_count": true,
            "auto_keep": true
          },
          "raw": { "value": ${attribute.raw}, "string": "${attribute.raw}" }
        }
        """
    }
    val rotation = rotationRate?.let { "\"rotation_rate\": $it," }.orEmpty()
    val json = """
        {
          "smartctl": { "version": [7, 4], "exit_status": 0 },
          "model_name": "test drive",
          $rotation
          "ata_smart_attributes": { "revision": 16, "table": [$table] },
          "power_on_time": { "hours": 864 },
          "power_cycle_count": 12,
          "temperature": { "current": 47 }
        }
    """
    return mapper.readValue(json, SmartCtl.Output::class.java)
}

fun nvmeSmartctlOutput(percentageUsed: Int): SmartCtl.Output = mapper.readValue(
    """
    {
      "nvme_smart_health_information_log": { "percentage_used": $percentageUsed, "media_errors": 0 },
      "temperature": { "current": 40 }
    }
    """,
    SmartCtl.Output::class.java
)
