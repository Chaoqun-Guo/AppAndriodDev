package com.gogogo.appgo.data

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class SlippyTileCoord(
    val zoom: Int,
    val x: Int,
    val y: Int,
    val pixelX: Int,
    val pixelY: Int,
)

/**
 * Pure Kotlin decoder for open-source Mapzen / AWS Open Data Terrarium PNG Raster-DEM tiles.
 * Formula: elevationMeters = (R * 256 + G + B / 256) - 32768
 * Zero API key required, zero third-party commercial SDKs.
 */
object TerrariumDemDecoder {

    const val TILE_SIZE = 256
    const val MAX_ZOOM = 15

    fun buildTileUrl(zoom: Int, x: Int, y: Int): String =
        "https://elevation-tiles-prod.s3.amazonaws.com/terrarium/$zoom/$x/$y.png"

    fun decodeElevationMeters(red: Int, green: Int, blue: Int): Double {
        val r = red.coerceIn(0, 255)
        val g = green.coerceIn(0, 255)
        val b = blue.coerceIn(0, 255)
        return (r * 256.0 + g + b / 256.0) - 32768.0
    }

    fun decodeArgbPixel(argb: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return decodeElevationMeters(r, g, b)
    }

    fun latLonToTilePixel(
        latitude: Double,
        longitude: Double,
        zoom: Int,
        tileSize: Int = TILE_SIZE,
    ): SlippyTileCoord {
        val z = zoom.coerceIn(0, MAX_ZOOM)
        val n = (1 shl z).toDouble()
        val latRad = Math.toRadians(latitude.coerceIn(-85.0511, 85.0511))
        val fx = ((longitude + 180.0) / 360.0) * n
        val fy = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n
        val maxIdx = (1 shl z) - 1
        val tx = floor(fx).toInt().coerceIn(0, maxIdx)
        val ty = floor(fy).toInt().coerceIn(0, maxIdx)
        val px = ((fx - tx) * tileSize).toInt().coerceIn(0, tileSize - 1)
        val py = ((fy - ty) * tileSize).toInt().coerceIn(0, tileSize - 1)
        return SlippyTileCoord(zoom = z, x = tx, y = ty, pixelX = px, pixelY = py)
    }

    /**
     * Computes hillshade luminance in 0..255 from elevation gradients (dz/dx East, dz/dy North)
     * in meters per meter using the exact Lambertian normal · sun dot product.
     */
    fun computeHillshade(
        dzDx: Double,
        dzDy: Double,
        sunAzimuthDeg: Double = 315.0,
        sunAltitudeDeg: Double = 45.0,
        zFactor: Double = 1.0,
    ): Int {
        val az = Math.toRadians(sunAzimuthDeg)
        val alt = Math.toRadians(sunAltitudeDeg.coerceIn(0.0, 90.0))
        val sx = sin(az) * cos(alt)
        val sy = cos(az) * cos(alt)
        val sz = sin(alt)

        val nx = -dzDx * zFactor
        val ny = -dzDy * zFactor
        val nz = 1.0
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)

        val shade = (nx * sx + ny * sy + nz * sz) / nLen
        return (shade.coerceIn(0.0, 1.0) * 255.0).toInt()
    }

    /** Ground resolution in meters per pixel at a given latitude and zoom level. */
    fun metersPerPixel(latitude: Double, zoom: Int): Double =
        156543.03392 * cos(Math.toRadians(latitude.coerceIn(-85.0, 85.0))) / 2.0.pow(zoom)
}
