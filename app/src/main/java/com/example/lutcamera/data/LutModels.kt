package com.example.lutcamera.data

import java.nio.ByteBuffer

/**
 * 3D LUT packed as RGBA8 bytes (size^3 * 4) for universal GL_LINEAR
 * trilinear filtering on OpenGL ES 3.0 GPUs (including Adreno 616).
 */
class LutCube(
    val size: Int,
    val rgbData: ByteBuffer
)

data class LutPreset(
    val id: String,
    val name: String,
    val assetPath: String? = null,
    val filePath: String? = null,
    val isBuiltIn: Boolean = true
) {
    val isOriginal: Boolean get() = assetPath == null && filePath == null

    companion object {
        val ORIGINAL = LutPreset(id = "original", name = "Original")
    }
}
