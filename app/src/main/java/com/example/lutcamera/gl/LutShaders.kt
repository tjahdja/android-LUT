package com.example.lutcamera.gl

import android.opengl.GLES30
import com.example.lutcamera.data.LutCube

object LutShaders {

    val PREVIEW_VERTEX = """
        #version 300 es
        layout(location = 0) in vec4 aPosition;
        layout(location = 1) in vec4 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform vec2 uCropScale;
        out vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vec2 centered = (aTexCoord.xy - 0.5) * uCropScale + 0.5;
            vTexCoord = (uTexMatrix * vec4(centered, 0.0, 1.0)).xy;
        }
    """.trimIndent()

    val PREVIEW_FRAGMENT = """
        #version 300 es
        #extension GL_OES_EGL_image_external_essl3 : require
        precision mediump float;
        precision mediump sampler3D;

        in vec2 vTexCoord;
        uniform samplerExternalOES uCameraTex;
        uniform sampler3D uLutTex;
        uniform int uHasLut;
        uniform float uLutSize;
        uniform float uIntensity;
        out vec4 fragColor;

        void main() {
            vec4 src = texture(uCameraTex, vTexCoord);
            if (uHasLut == 1 && uIntensity > 0.001) {
                vec3 clamped = clamp(src.rgb, 0.0, 1.0);
                vec3 coord = (clamped * (uLutSize - 1.0) + 0.5) / uLutSize;
                vec3 graded = texture(uLutTex, coord).rgb;
                fragColor = vec4(mix(clamped, graded, uIntensity), src.a);
            } else {
                fragColor = src;
            }
        }
    """.trimIndent()

    val OFFSCREEN_VERTEX = """
        #version 300 es
        layout(location = 0) in vec4 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            // Flip Y so glReadPixels matches Android Bitmap top-to-bottom layout
            vTexCoord = vec2(aTexCoord.x, 1.0 - aTexCoord.y);
        }
    """.trimIndent()

    val OFFSCREEN_FRAGMENT = """
        #version 300 es
        precision highp float;
        precision mediump sampler3D;

        in vec2 vTexCoord;
        uniform sampler2D uImageTex;
        uniform sampler3D uLutTex;
        uniform float uLutSize;
        uniform float uIntensity;
        out vec4 fragColor;

        void main() {
            vec4 src = texture(uImageTex, vTexCoord);
            vec3 clamped = clamp(src.rgb, 0.0, 1.0);
            vec3 coord = (clamped * (uLutSize - 1.0) + 0.5) / uLutSize;
            vec3 graded = texture(uLutTex, coord).rgb;
            fragColor = vec4(mix(clamped, graded, uIntensity), src.a);
        }
    """.trimIndent()

    fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)

        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            error("GL program link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("GL shader compile failed: $log")
        }
        return shader
    }

    fun uploadLutTexture3D(lut: LutCube, existingTexId: Int = 0): Int {
        val texId = if (existingTexId != 0) {
            existingTexId
        } else {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            ids[0]
        }

        val bufferCopy = lut.rgbData.duplicate()
        bufferCopy.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            GLES30.GL_RGBA8,
            lut.size,
            lut.size,
            lut.size,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            bufferCopy
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        return texId
    }
}
