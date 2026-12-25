package com.gogogo.appgo.domain.sensor

/**
 * Pure Kotlin parser for the standard Bluetooth SIG GATT Heart Rate Measurement
 * characteristic (UUID 0x2A37 inside Heart Rate Service 0x180D).
 *
 * Byte layout (Bluetooth GATT Spec):
 * - Byte 0: Flags
 *   - Bit 0: Heart Rate Value Format (0 = uint8, 1 = uint16 LE)
 *   - Bits 1..2: Sensor Contact Status (2 = not detected, 3 = detected)
 *   - Bit 3: Energy Expended Status (1 = uint16 LE follows)
 *   - Bit 4: RR-Interval values present (sequence of uint16 LE in 1/1024 s)
 */
data class HeartRateMeasurement(
    val bpm: Int,
    val sensorContactSupported: Boolean = false,
    val sensorContactDetected: Boolean = false,
    val rrIntervalsMs: List<Int> = emptyList(),
)

object HeartRateParser {
    fun parse(raw: ByteArray): HeartRateMeasurement? {
        if (raw.size < 2) return null
        val flags = raw[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0
        val contactBits = (flags shr 1) and 0x03
        val contactSupported = (contactBits and 0x02) != 0
        val contactDetected = contactBits == 0x03
        val hasEnergy = (flags and 0x08) != 0
        val hasRr = (flags and 0x10) != 0

        var offset = 1
        val bpm = if (isUint16) {
            if (raw.size < offset + 2) return null
            val lo = raw[offset].toInt() and 0xFF
            val hi = raw[offset + 1].toInt() and 0xFF
            offset += 2
            (hi shl 8) or lo
        } else {
            val value = raw[offset].toInt() and 0xFF
            offset += 1
            value
        }

        if (bpm !in 20..260) return null

        if (hasEnergy && raw.size >= offset + 2) {
            offset += 2
        }

        val rrIntervals = mutableListOf<Int>()
        if (hasRr) {
            while (raw.size >= offset + 2) {
                val lo = raw[offset].toInt() and 0xFF
                val hi = raw[offset + 1].toInt() and 0xFF
                val rawRr = (hi shl 8) or lo
                val ms = ((rawRr * 1000L) / 1024L).toInt()
                if (ms > 0) rrIntervals.add(ms)
                offset += 2
            }
        }

        return HeartRateMeasurement(
            bpm = bpm,
            sensorContactSupported = contactSupported,
            sensorContactDetected = contactDetected,
            rrIntervalsMs = rrIntervals,
        )
    }
}
