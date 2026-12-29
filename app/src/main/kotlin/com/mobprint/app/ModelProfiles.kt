package com.mobprint.app

import android.hardware.usb.UsbDevice
import dev.jenil.capt.ModelProfile
import java.util.Locale

/** Which CAPT engine dialect the app should speak. */
enum class ProtocolMode {
    /** Pick from USB PID and the IEEE-1284 model string. */
    AUTO,

    /** LBP3010 / LBP3018 / LBP3050 / LBP3100 / LBP3108 / LBP3150. */
    LBP3010,

    /** LBP2900 / LBP3000. */
    LEGACY,
}

object ModelProfiles {
    const val CANON_VENDOR_ID = 0x04A9
    const val PID_LBP2900 = 0x2676
    const val PID_LBP3000 = 0x26B0
    const val PID_LBP3010_FAMILY = 0x26DA
    const val PID_LBP3100_FAMILY = 0x26DB

    private val lbp3010FamilyNames = listOf(
        "LBP3010", "LBP3018", "LBP3050", "LBP3100", "LBP3108", "LBP3150",
    )

    /** Pull MDL/MODEL out of the IEEE-1284 device ID string. */
    fun parseModel(deviceId: String): String {
        for (field in deviceId.split(';')) {
            val idx = field.indexOf(':')
            if (idx <= 0) continue
            val key = field.substring(0, idx).trim().uppercase(Locale.US)
            if (key == "MDL" || key == "MODEL") return field.substring(idx + 1).trim()
        }
        return deviceId.trim()
    }

    fun select(device: UsbDevice, model: String, mode: ProtocolMode): ModelProfile {
        val upper = model.uppercase(Locale.US)
        val family = device.productId == PID_LBP3010_FAMILY ||
            device.productId == PID_LBP3100_FAMILY ||
            lbp3010FamilyNames.any { upper.contains(it) }

        return when (mode) {
            ProtocolMode.LBP3010 -> ModelProfile.LBP3010
            ProtocolMode.LEGACY -> ModelProfile.LBP2900
            ProtocolMode.AUTO -> if (family) ModelProfile.LBP3010 else ModelProfile.LBP2900
        }
    }
}
