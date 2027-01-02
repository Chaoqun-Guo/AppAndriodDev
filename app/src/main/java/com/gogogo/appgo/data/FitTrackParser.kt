package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsTrackPoint

/**
 * Clean-room, zero-dependency pure Kotlin binary decoder for the public Garmin FIT File Protocol
 * (Apache-2.0). Extracts GPS track points from Record messages (`globalMesgNum == 20`):
 * latitude/longitude semicircles, timestamps (1989-12-31 epoch), altitude/enhanced_altitude,
 * speed/enhanced_speed, and heart rate. Safely skips unknown messages and developer fields.
 */
object FitTrackParser {
    const val MAX_FIT_BYTES = 25 * 1024 * 1024 // 25 MB safety limit
    const val MAX_POINTS = 100_000

    private const val FIT_EPOCH_UNIX_SECONDS = 631_065_600L // 1989-12-31T00:00:00Z
    private const val SEMICIRCLES_TO_DEG = 180.0 / 2_147_483_648.0 // 180 / 2^31
    private const val GLOBAL_MSG_RECORD = 20

    private const val FIELD_TIMESTAMP = 253
    private const val FIELD_POSITION_LAT = 0
    private const val FIELD_POSITION_LONG = 1
    private const val FIELD_ALTITUDE = 2
    private const val FIELD_HEART_RATE = 3
    private const val FIELD_SPEED = 6
    private const val FIELD_ENHANCED_SPEED = 73
    private const val FIELD_ENHANCED_ALTITUDE = 78

    private const val INVALID_SINT32 = 0x7FFF_FFFF
    private const val INVALID_UINT32 = 0xFFFF_FFFFL
    private const val INVALID_UINT16 = 0xFFFF
    private const val INVALID_UINT8 = 0xFF

    private data class FieldDef(val num: Int, val size: Int, val baseType: Int)
    private data class MessageDef(
        val globalMsgNum: Int,
        val bigEndian: Boolean,
        val fields: List<FieldDef>,
        val devFieldTotalBytes: Int,
    )

    fun isLikelyFitBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val headerSize = bytes[0].toInt() and 0xFF
        if (headerSize != 12 && headerSize != 14) return false
        return bytes[8] == '.'.code.toByte() &&
            bytes[9] == 'F'.code.toByte() &&
            bytes[10] == 'I'.code.toByte() &&
            bytes[11] == 'T'.code.toByte()
    }

    fun parseTrackPoints(bytes: ByteArray): Result<List<GpsTrackPoint>> = runCatching {
        require(bytes.size <= MAX_FIT_BYTES) { "FIT file exceeds 25 MB safety limit" }
        require(isLikelyFitBytes(bytes)) { "Invalid FIT file header" }

        val headerSize = bytes[0].toInt() and 0xFF
        require(bytes.size >= headerSize) { "Truncated FIT header" }
        val declaredDataSize = readUInt32LE(bytes, 4)
        require(declaredDataSize >= 0L) { "Invalid FIT data size" }
        val dataEnd = minOf(bytes.size.toLong(), headerSize.toLong() + declaredDataSize).toInt()
        require(dataEnd > headerSize) { "Empty FIT data payload" }

        val localDefs = arrayOfNulls<MessageDef>(16)
        val points = ArrayList<GpsTrackPoint>()
        var lastTimestampSec = 0L
        var pos = headerSize

        while (pos < dataEnd && points.size < MAX_POINTS) {
            val recordHeader = bytes[pos++].toInt() and 0xFF

            if ((recordHeader and 0x80) != 0) {
                // Compressed timestamp data message header
                val localMsgType = (recordHeader shr 5) and 0x03
                val timeOffset = recordHeader and 0x1F
                val def = localDefs[localMsgType] ?: error("Missing FIT definition for compressed local type $localMsgType")
                val masked = (lastTimestampSec and 0x1FL).toInt()
                lastTimestampSec = if (timeOffset >= masked) {
                    (lastTimestampSec and 0x1FL.inv()) + timeOffset
                } else {
                    (lastTimestampSec and 0x1FL.inv()) + timeOffset + 32L
                }
                val (nextPos, pt) = readDataMessage(bytes, pos, dataEnd, def, lastTimestampSec)
                pos = nextPos
                if (pt != null) points.add(pt)
                continue
            }

            val isDefinition = (recordHeader and 0x40) != 0
            val hasDevFields = (recordHeader and 0x20) != 0
            val localMsgType = recordHeader and 0x0F

            if (isDefinition) {
                // reserved (1) + architecture (1) + global msg num (2) + num fields (1)
                if (pos + 5 > dataEnd) break
                pos += 1 // reserved byte
                val bigEndian = (bytes[pos++].toInt() and 0xFF) == 1
                val globalMsgNum = readUInt16(bytes, pos, bigEndian)
                pos += 2
                val numFields = bytes[pos++].toInt() and 0xFF
                if (pos + numFields * 3 > dataEnd) break
                val fields = ArrayList<FieldDef>(numFields)
                for (i in 0 until numFields) {
                    val fNum = bytes[pos++].toInt() and 0xFF
                    val fSize = bytes[pos++].toInt() and 0xFF
                    val fType = bytes[pos++].toInt() and 0xFF
                    fields.add(FieldDef(fNum, fSize, fType))
                }
                var devTotal = 0
                if (hasDevFields) {
                    if (pos >= dataEnd) break
                    val numDev = bytes[pos++].toInt() and 0xFF
                    if (pos + numDev * 3 > dataEnd) break
                    for (i in 0 until numDev) {
                        pos += 1 // field_num
                        devTotal += bytes[pos++].toInt() and 0xFF
                        pos += 1 // dev_data_index
                    }
                }
                localDefs[localMsgType] = MessageDef(
                    globalMsgNum = globalMsgNum,
                    bigEndian = bigEndian,
                    fields = fields,
                    devFieldTotalBytes = devTotal,
                )
            } else {
                val def = localDefs[localMsgType] ?: break
                val (nextPos, pt) = readDataMessage(bytes, pos, dataEnd, def, lastTimestampSec)
                if (pt != null) {
                    if (pt.timestampMillis > 0L) {
                        lastTimestampSec = (pt.timestampMillis / 1000L) - FIT_EPOCH_UNIX_SECONDS
                    }
                    points.add(pt)
                }
                pos = nextPos
            }
        }

        // Handle any trailing CRC check safely without failing on optional zero CRC
        require(points.isNotEmpty()) { "FIT file contains no valid GPS track points" }
        points
    }

    private fun readDataMessage(
        bytes: ByteArray,
        startPos: Int,
        dataEnd: Int,
        def: MessageDef,
        fallbackTimestampSec: Long,
    ): Pair<Int, GpsTrackPoint?> {
        var pos = startPos
        val totalLen = def.fields.sumOf { it.size } + def.devFieldTotalBytes
        if (pos + totalLen > dataEnd) return dataEnd to null

        if (def.globalMsgNum != GLOBAL_MSG_RECORD) {
            return (pos + totalLen) to null
        }

        var latRaw: Int? = null
        var lonRaw: Int? = null
        var tsSec: Long? = null
        var altRaw: Double? = null
        var enhAltRaw: Double? = null
        var speedRaw: Double? = null
        var enhSpeedRaw: Double? = null
        var hrRaw: Int? = null

        for (field in def.fields) {
            val fPos = pos
            pos += field.size
            when (field.num) {
                FIELD_TIMESTAMP -> if (field.size == 4) {
                    val v = readUInt32(bytes, fPos, def.bigEndian)
                    if (v != INVALID_UINT32) tsSec = v
                }
                FIELD_POSITION_LAT -> if (field.size == 4) {
                    val v = readSInt32(bytes, fPos, def.bigEndian)
                    if (v != INVALID_SINT32) latRaw = v
                }
                FIELD_POSITION_LONG -> if (field.size == 4) {
                    val v = readSInt32(bytes, fPos, def.bigEndian)
                    if (v != INVALID_SINT32) lonRaw = v
                }
                FIELD_ALTITUDE -> if (field.size == 2) {
                    val v = readUInt16(bytes, fPos, def.bigEndian)
                    if (v != INVALID_UINT16) altRaw = v / 5.0 - 500.0
                }
                FIELD_ENHANCED_ALTITUDE -> if (field.size == 4) {
                    val v = readUInt32(bytes, fPos, def.bigEndian)
                    if (v != INVALID_UINT32) enhAltRaw = v / 5.0 - 500.0
                }
                FIELD_SPEED -> if (field.size == 2) {
                    val v = readUInt16(bytes, fPos, def.bigEndian)
                    if (v != INVALID_UINT16) speedRaw = v / 1000.0
                }
                FIELD_ENHANCED_SPEED -> if (field.size == 4) {
                    val v = readUInt32(bytes, fPos, def.bigEndian)
                    if (v != INVALID_UINT32) enhSpeedRaw = v / 1000.0
                }
                FIELD_HEART_RATE -> if (field.size == 1) {
                    val v = bytes[fPos].toInt() and 0xFF
                    if (v != INVALID_UINT8 && v in 20..250) hrRaw = v
                }
            }
        }
        pos += def.devFieldTotalBytes

        val lat = latRaw?.let { it * SEMICIRCLES_TO_DEG } ?: return pos to null
        val lon = lonRaw?.let { it * SEMICIRCLES_TO_DEG } ?: return pos to null
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            return pos to null
        }
        val effectiveSec = tsSec ?: fallbackTimestampSec
        val epochMillis = if (effectiveSec > 0L) (effectiveSec + FIT_EPOCH_UNIX_SECONDS) * 1000L else 0L
        return pos to GpsTrackPoint(
            latitude = lat,
            longitude = lon,
            altitudeMeters = (enhAltRaw ?: altRaw)?.takeIf { it.isFinite() },
            timestampMillis = epochMillis,
            speedMps = (enhSpeedRaw ?: speedRaw)?.takeIf { it.isFinite() && it >= 0.0 },
            heartRateBpm = hrRaw,
        )
    }

    private fun readUInt16(bytes: ByteArray, offset: Int, bigEndian: Boolean): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        return if (bigEndian) (b0 shl 8) or b1 else (b1 shl 8) or b0
    }

    private fun readSInt32(bytes: ByteArray, offset: Int, bigEndian: Boolean): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        val b2 = bytes[offset + 2].toInt() and 0xFF
        val b3 = bytes[offset + 3].toInt() and 0xFF
        return if (bigEndian) {
            (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        } else {
            (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }
    }

    private fun readUInt32(bytes: ByteArray, offset: Int, bigEndian: Boolean): Long =
        readSInt32(bytes, offset, bigEndian).toLong() and 0xFFFF_FFFFL

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long =
        readUInt32(bytes, offset, bigEndian = false)
}
