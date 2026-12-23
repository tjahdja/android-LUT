package com.example.lutcamera.data

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Parses Adobe/Resolve .cube 3D LUT files into an RGBA8 direct ByteBuffer
 * ordered for OpenGL GL_TEXTURE_3D (R varies fastest, then G, then B).
 */
object CubeParser {

    fun parse(inputStream: InputStream): LutCube {
        var size = -1
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        var buffer: ByteBuffer? = null
        var count = 0
        var expected = 0

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
            var rawLine: String?
            while (reader.readLine().also { rawLine = it } != null) {
                val line = rawLine!!.trim()
                if (line.isEmpty() || line.startsWith("#")) continue

                when {
                    line.startsWith("TITLE", ignoreCase = true) -> Unit
                    line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                        val parts = line.split(WHITESPACE)
                        require(parts.size >= 2) { "Invalid LUT_3D_SIZE line: $line" }
                        size = parts[1].toInt()
                        require(size in 2..128) { "Unsupported LUT_3D_SIZE: $size" }
                        expected = size * size * size
                        buffer = ByteBuffer.allocateDirect(expected * 4)
                    }
                    line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                        val p = line.split(WHITESPACE)
                        if (p.size >= 4) {
                            domainMin = floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat())
                        }
                    }
                    line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                        val p = line.split(WHITESPACE)
                        if (p.size >= 4) {
                            domainMax = floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat())
                        }
                    }
                    line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                        error("1D .cube LUTs are not supported yet")
                    }
                    else -> {
                        val parts = line.split(WHITESPACE)
                        if (parts.size < 3) continue
                        val target = buffer ?: error("LUT_3D_SIZE missing before data rows")
                        if (count >= expected) continue

                        val r = normalize(parts[0].toFloat(), domainMin[0], domainMax[0])
                        val g = normalize(parts[1].toFloat(), domainMin[1], domainMax[1])
                        val b = normalize(parts[2].toFloat(), domainMin[2], domainMax[2])

                        target.put(r)
                        target.put(g)
                        target.put(b)
                        target.put(255.toByte())
                        count++
                    }
                }
            }
        }

        val finalBuffer = buffer ?: error("Missing LUT_3D_SIZE header")
        require(count == expected) { "Expected $expected LUT entries, got $count" }
        finalBuffer.position(0)
        return LutCube(size = size, rgbData = finalBuffer)
    }

    private fun normalize(value: Float, min: Float, max: Float): Byte {
        val span = if (max - min != 0f) max - min else 1f
        val norm = ((value - min) / span).coerceIn(0f, 1f)
        return (norm * 255f).roundToInt().toByte()
    }

    private val WHITESPACE = Regex("\\s+")
}
