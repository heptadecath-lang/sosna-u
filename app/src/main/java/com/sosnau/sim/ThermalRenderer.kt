package com.sosnau.sim

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Полноэкранный квад с тепловым шейдером (white-hot). Шаг 2 дорожной карты. */
class ThermalRenderer : GLSurfaceView.Renderer {
    private var program = 0
    private var timeLoc = -1
    private var startNs = 0L

    private val quad: java.nio.FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
        }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = link(VERT, FRAG)
        timeLoc = GLES30.glGetUniformLocation(program, "uTime")
        startNs = System.nanoTime()
        GLES30.glClearColor(0f, 0f, 0f, 1f)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES30.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(program)
        val t = (System.nanoTime() - startNs) / 1e9f
        GLES30.glUniform1f(timeLoc, t)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quad)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
        return s
    }

    private fun link(vs: String, fs: String): Int {
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glBindAttribLocation(p, 0, "aPos")
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetProgramInfoLog(p) }
        return p
    }

    companion object {
        private const val VERT = """#version 300 es
in vec2 aPos;
out vec2 vUv;
void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }
"""

        private const val FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform float uTime;

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

void main() {
    vec2 uv = vUv;
    float horizon = 0.45;
    float heat;
    if (uv.y > horizon) {
        heat = 0.03;
    } else {
        heat = 0.08 + 0.05 * hash(floor(uv * 120.0));
    }
    vec2 eng = vec2(0.55, 0.40);
    heat += 0.85 * exp(-dot(uv - eng, uv - eng) * 90.0);
    heat += 0.25 * exp(-pow((uv.y - 0.34) * 40.0, 2.0));

    float grain = (hash(uv * 800.0 + uTime) - 0.5) * 0.06;
    float flicker = 1.0 + 0.02 * sin(uTime * 50.0);
    float agc = 1.0 + 0.05 * sin(uTime * 0.8);
    float vig = 1.0 - 0.35 * dot(uv - 0.5, uv - 0.5);
    float v = clamp((heat * agc * flicker + grain) * vig, 0.0, 1.0);

    fragColor = vec4(vec3(v), 1.0);
}
"""
    }
}
