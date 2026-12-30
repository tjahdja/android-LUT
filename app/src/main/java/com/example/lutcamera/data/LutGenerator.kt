package com.example.lutcamera.data

import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Slider parameters for in-app 3D LUT creation.
 * Ranges are normalized around 0f (neutral), except [fade] which is 0f..1f.
 */
data class LutParams(
    val exposure: Float = 0f,        // -1f..1f (EV stops)
    val contrast: Float = 0f,        // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val fade: Float = 0f,            //  0f..1f (shadow lift / matte black)
    val saturation: Float = 0f,      // -1f..1f
    val temperature: Float = 0f,     // -1f..1f (cool <-> warm)
    val tint: Float = 0f,            // -1f..1f (green <-> magenta)
    val splitTone: Float = 0f        // -1f..1f (teal/orange <-> warm/cool)
) {
    val isIdentity: Boolean
        get() = abs(exposure) < EPS &&
            abs(contrast) < EPS &&
            abs(highlights) < EPS &&
            abs(fade) < EPS &&
            abs(saturation) < EPS &&
            abs(temperature) < EPS &&
            abs(tint) < EPS &&
            abs(splitTone) < EPS

    private companion object {
        const val EPS = 0.001f
    }
}

/**
 * Generates RGBA8 [LutCube] instances for live preview and writes
 * standard Adobe/Resolve .cube 3D LUT text files.
 */
object LutGenerator {

    const val DEFAULT_SIZE = 17

    fun buildCube(params: LutParams, size: Int = DEFAULT_SIZE): LutCube {
        require(size in 2..128) { "Unsupported LUT size: $size" }
        val buffer = ByteBuffer.allocateDirect(size * size * size * 4)
        val out = FloatArray(3)
        val denom = (size - 1).toFloat()

        for (bIndex in 0 until size) {
            val b = bIndex / denom
            for (gIndex in 0 until size) {
                val g = gIndex / denom
                for (rIndex in 0 until size) {
                    val r = rIndex / denom
                    grade(r, g, b, params, out)
                    buffer.put((out[0] * 255f).roundToInt().toByte())
                    buffer.put((out[1] * 255f).roundToInt().toByte())
                    buffer.put((out[2] * 255f).roundToInt().toByte())
                    buffer.put(255.toByte())
                }
            }
        }
        buffer.position(0)
        return LutCube(size = size, rgbData = buffer)
    }

    fun writeCube(
        params: LutParams,
        title: String,
        outputStream: OutputStream,
        size: Int = DEFAULT_SIZE
    ) {
        require(size in 2..128) { "Unsupported LUT size: $size" }
        val cleanTitle = title.replace("\"", "'").trim().ifEmpty { "Custom LUT" }
        val out = FloatArray(3)
        val denom = (size - 1).toFloat()

        BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8)).use { writer ->
            writer.write("TITLE \"$cleanTitle\"\n")
            writer.write("LUT_3D_SIZE $size\n")
            writer.write("DOMAIN_MIN 0.0 0.0 0.0\n")
            writer.write("DOMAIN_MAX 1.0 1.0 1.0\n")
            for (bIndex in 0 until size) {
                val b = bIndex / denom
                for (gIndex in 0 until size) {
                    val g = gIndex / denom
                    for (rIndex in 0 until size) {
                        val r = rIndex / denom
                        grade(r, g, b, params, out)
                        writer.write(
                            String.format(
                                Locale.US,
                                "%.6f %.6f %.6f\n",
                                out[0],
                                out[1],
                                out[2]
                            )
                        )
                    }
                }
            }
        }
    }

    internal fun grade(
        inR: Float,
        inG: Float,
        inB: Float,
        params: LutParams,
        out: FloatArray
    ) {
        var r = inR
        var g = inG
        var b = inB

        // 1. Exposure (EV multiplier)
        if (params.exposure != 0f) {
            val gain = 2f.pow(params.exposure)
            r = (r * gain).coerceIn(0f, 1f)
            g = (g * gain).coerceIn(0f, 1f)
            b = (b * gain).coerceIn(0f, 1f)
        }

        // 2. White balance (Temperature & Tint)
        if (params.temperature != 0f || params.tint != 0f) {
            val temp = params.temperature * 0.12f
            val tint = params.tint * 0.08f
            r = (r + temp + tint * 0.35f).coerceIn(0f, 1f)
            g = (g - tint).coerceIn(0f, 1f)
            b = (b - temp + tint * 0.35f).coerceIn(0f, 1f)
        }

        // 3. Highlights recovery / boost weighted by luminance^2
        if (params.highlights != 0f) {
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val delta = params.highlights * 0.25f * luma * luma
            r = (r + delta).coerceIn(0f, 1f)
            g = (g + delta).coerceIn(0f, 1f)
            b = (b + delta).coerceIn(0f, 1f)
        }

        // 4. Contrast around mid-gray (0.5)
        if (params.contrast != 0f) {
            val factor = 1f + params.contrast * 0.65f
            r = ((r - 0.5f) * factor + 0.5f).coerceIn(0f, 1f)
            g = ((g - 0.5f) * factor + 0.5f).coerceIn(0f, 1f)
            b = ((b - 0.5f) * factor + 0.5f).coerceIn(0f, 1f)
        }

        // 5. Split toning (negative: teal shadows + orange highlights; positive: inverse)
        if (params.splitTone != 0f) {
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val shadowW = (1f - luma) * (1f - luma)
            val highW = luma * luma
            val st = -params.splitTone * 0.14f
            r = (r - st * 0.6f * shadowW + st * 0.8f * highW).coerceIn(0f, 1f)
            g = (g + st * 0.2f * shadowW + st * 0.2f * highW).coerceIn(0f, 1f)
            b = (b + st * 0.8f * shadowW - st * 0.8f * highW).coerceIn(0f, 1f)
        }

        // 6. Saturation (Rec.709 luminance)
        if (params.saturation != 0f) {
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val sat = (1f + params.saturation).coerceAtLeast(0f)
            r = (luma + (r - luma) * sat).coerceIn(0f, 1f)
            g = (luma + (g - luma) * sat).coerceIn(0f, 1f)
            b = (luma + (b - luma) * sat).coerceIn(0f, 1f)
        }

        // 7. Fade / shadow lift (matte analog blacks)
        if (params.fade > 0f) {
            val lift = params.fade.coerceIn(0f, 1f) * 0.15f
            r = (lift + (1f - lift) * r).coerceIn(0f, 1f)
            g = (lift + (1f - lift) * g).coerceIn(0f, 1f)
            b = (lift + (1f - lift) * b).coerceIn(0f, 1f)
        }

        out[0] = r
        out[1] = g
        out[2] = b
    }
}
