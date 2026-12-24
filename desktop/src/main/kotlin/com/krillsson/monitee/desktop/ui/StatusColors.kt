package com.krillsson.monitee.desktop.ui

import androidx.compose.ui.graphics.Color
import com.krillsson.monitee.desktop.status.DisplayStatus

fun DisplayStatus.color(): Color = when (this) {
    DisplayStatus.RUNNING -> Color(0xFF2E7D32)
    DisplayStatus.STARTING, DisplayStatus.STOPPING -> Color(0xFFF9A825)
    DisplayStatus.NOT_RESPONDING, DisplayStatus.FAILED -> Color(0xFFC62828)
    DisplayStatus.STOPPED, DisplayStatus.NOT_INSTALLED, DisplayStatus.UNKNOWN -> Color(0xFF757575)
}
