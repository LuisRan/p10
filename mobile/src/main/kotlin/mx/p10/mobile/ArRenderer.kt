package mx.p10.mobile

import android.graphics.Color
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import com.google.ar.core.Anchor
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ArRenderer(
    private val tone: Int,
    private val updateState: (String, Boolean, Boolean) -> Unit,
) : GLSurfaceView.Renderer {
    private var session: Session? = null
    private var anchor: Anchor? = null
    private var angle = 0f
    private var pendingTap: Pair<Float, Float>? = null
    private var width = 1
    private var height = 1
    private var rotation = 0
    private var geometryDirty = true
    private var texture = 0
    private var background = 0
    private var objectProgram = 0
    private var previous = ""
    private var wasTracking = false
    private var lostTracking = false
    private var recoveringUntil = 0L
    private var start = 0L
    private var frames = 0
    private var cpuNanos = 0L

    private val quad = floats(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val uv = floats(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f)
    private val cameraView = FloatArray(16)
    private val projection = FloatArray(16)
    private val model = FloatArray(16)
    private val viewModel = FloatArray(16)
    private val mvp = FloatArray(16)
    private val cube = cubeVertices()
    private val parts = arrayOf(
        floatArrayOf(0f, .10f, 0f, .18f, .15f, .15f, Color.red(tone) / 255f, Color.green(tone) / 255f, Color.blue(tone) / 255f),
        floatArrayOf(-.19f, .10f, 0f, .20f, .024f, .12f, .19f, .53f, .86f),
        floatArrayOf(.19f, .10f, 0f, .20f, .024f, .12f, .19f, .53f, .86f),
        floatArrayOf(0f, .21f, 0f, .025f, .10f, .025f, .82f, .89f, .96f),
    )

    fun attach(value: Session, displayRotation: Int) {
        session = value
        rotation = displayRotation
        geometryDirty = true
        start = SystemClock.elapsedRealtime()
        frames = 0
        cpuNanos = 0
    }

    fun detach() {
        val duration = SystemClock.elapsedRealtime() - start
        if (frames > 0 && duration > 0) {
            Log.i("OrbitaAR", "durationMs=$duration frames=$frames fps=${1000.0 * frames / duration} cpuMeanMs=${cpuNanos / frames / 1_000_000.0}")
        }
        anchor?.detach()
        anchor = null
        session = null
        pendingTap = null
        previous = ""
        wasTracking = false
        lostTracking = false
        recoveringUntil = 0
    }

    fun tap(x: Float, y: Float) { pendingTap = x to y }

    fun rotate() { angle = (angle + 30f) % 360f }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        glClearColor(.06f, .09f, .14f, 1f)
        val name = IntArray(1)
        glGenTextures(1, name, 0)
        texture = name[0]
        glBindTexture(GL_TEXTURE_EXTERNAL_OES, texture)
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        background = program(
            "attribute vec2 position; attribute vec2 uv; varying vec2 tex; void main(){tex=uv; gl_Position=vec4(position,0.,1.);}",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 tex; uniform samplerExternalOES camera; void main(){gl_FragColor=texture2D(camera,tex);}",
        )
        objectProgram = program(
            "attribute vec4 position; attribute float shade; varying float light; uniform mat4 mvp; void main(){light=shade;gl_Position=mvp*position;}",
            "precision mediump float; varying float light; uniform vec3 color; void main(){gl_FragColor=vec4(color*light,1.);}",
        )
        geometryDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, newWidth: Int, newHeight: Int) {
        width = newWidth
        height = newHeight
        geometryDirty = true
        glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val active = session ?: return
        val frame = try {
            if (geometryDirty) {
                active.setCameraTextureName(texture)
                active.setDisplayGeometry(rotation, width, height)
            }
            active.update()
        } catch (error: Exception) {
            publish("Cámara RA interrumpida. Inicia la sesión de nuevo.", false, true)
            return
        }
        val renderStart = System.nanoTime()
        if (geometryDirty || frame.hasDisplayGeometryChanged()) {
            quad.position(0)
            uv.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, uv)
            geometryDirty = false
        }
        if (frame.timestamp != 0L) drawCamera()
        val camera = frame.camera
        val tap = pendingTap
        pendingTap = null
        if (camera.trackingState != TrackingState.TRACKING) {
            if (wasTracking) lostTracking = true
            publish(if (lostTracking) "Seguimiento perdido. Enfoca una superficie iluminada." else "Escaneando. Mueve el móvil lentamente.", false)
            recordFrame(renderStart)
            return
        }
        wasTracking = true
        if (tap != null) {
            val hit = frame.hitTest(tap.first, tap.second).firstOrNull { result ->
                val plane = result.trackable as? Plane ?: return@firstOrNull false
                plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING && plane.isPoseInPolygon(result.hitPose)
            }
            if (hit != null) {
                val replacement = hit.createAnchor()
                anchor?.detach()
                anchor = replacement
                angle = 0f
            }
        }
        val currentAnchor = anchor
        val placed = currentAnchor?.trackingState == TrackingState.TRACKING
        if (currentAnchor != null && !placed) lostTracking = true
        val ready = currentAnchor == null || placed
        if (lostTracking && ready) {
            lostTracking = false
            recoveringUntil = SystemClock.elapsedRealtime() + 1800
        }
        val planeFound = active.getAllTrackables(Plane::class.java).any {
            it.trackingState == TrackingState.TRACKING &&
                it.type == Plane.Type.HORIZONTAL_UPWARD_FACING && it.subsumedBy == null
        }
        val label = when {
            !ready -> "Seguimiento del anclaje perdido. Vuelve a mirar la superficie."
            SystemClock.elapsedRealtime() < recoveringUntil -> "Seguimiento recuperado."
            placed -> "Satélite anclado. Gíralo o toca otro punto del plano."
            planeFound -> "Superficie detectada. Toca el plano para anclar el satélite."
            else -> "Escaneando. Mueve el móvil lentamente sobre una mesa."
        }
        publish(label, placed)
        if (placed) {
            camera.getViewMatrix(cameraView, 0)
            camera.getProjectionMatrix(projection, 0, .05f, 30f)
            drawSatellite(checkNotNull(currentAnchor))
        }
        recordFrame(renderStart)
    }

    private fun recordFrame(renderStart: Long) {
        frames++
        cpuNanos += System.nanoTime() - renderStart
    }

    private fun publish(label: String, canRotate: Boolean, failed: Boolean = false) {
        if (label == previous) return
        previous = label
        updateState(label, canRotate, failed)
    }

    private fun drawCamera() {
        glDisable(GL_DEPTH_TEST)
        glDepthMask(false)
        glUseProgram(background)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_EXTERNAL_OES, texture)
        glUniform1i(glGetUniformLocation(background, "camera"), 0)
        val position = attribute(background, "position", 2, quad)
        val textureCoordinates = attribute(background, "uv", 2, uv)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisableVertexAttribArray(position)
        glDisableVertexAttribArray(textureCoordinates)
        glDepthMask(true)
    }

    private fun drawSatellite(current: Anchor) {
        glEnable(GL_DEPTH_TEST)
        glUseProgram(objectProgram)
        val position = attribute(objectProgram, "position", 3, cube, 16)
        val shade = attribute(objectProgram, "shade", 1, cube, 16, 3)
        val transform = glGetUniformLocation(objectProgram, "mvp")
        val color = glGetUniformLocation(objectProgram, "color")
        for (part in parts) {
            current.pose.toMatrix(model, 0)
            Matrix.rotateM(model, 0, angle, 0f, 1f, 0f)
            Matrix.translateM(model, 0, part[0], part[1], part[2])
            Matrix.scaleM(model, 0, part[3], part[4], part[5])
            Matrix.multiplyMM(viewModel, 0, cameraView, 0, model, 0)
            Matrix.multiplyMM(mvp, 0, projection, 0, viewModel, 0)
            glUniformMatrix4fv(transform, 1, false, mvp, 0)
            glUniform3f(color, part[6], part[7], part[8])
            glDrawArrays(GL_TRIANGLES, 0, 36)
        }
        glDisableVertexAttribArray(position)
        glDisableVertexAttribArray(shade)
    }

    private fun program(vertex: String, fragment: String): Int {
        val v = shader(GL_VERTEX_SHADER, vertex)
        val f = shader(GL_FRAGMENT_SHADER, fragment)
        return glCreateProgram().also {
            glAttachShader(it, v)
            glAttachShader(it, f)
            glLinkProgram(it)
            val status = IntArray(1)
            glGetProgramiv(it, GL_LINK_STATUS, status, 0)
            glDeleteShader(v)
            glDeleteShader(f)
            check(status[0] != 0) { glGetProgramInfoLog(it) }
        }
    }

    private fun shader(type: Int, source: String): Int = glCreateShader(type).also {
        glShaderSource(it, source)
        glCompileShader(it)
        val status = IntArray(1)
        glGetShaderiv(it, GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { glGetShaderInfoLog(it) }
    }

    private fun attribute(program: Int, name: String, size: Int, data: FloatBuffer, stride: Int = 0, offset: Int = 0): Int {
        val location = glGetAttribLocation(program, name)
        data.position(offset)
        glVertexAttribPointer(location, size, GL_FLOAT, false, stride, data)
        glEnableVertexAttribArray(location)
        return location
    }

    private fun cubeVertices(): FloatBuffer {
        val vertices = arrayOf(
            floatArrayOf(-.5f, -.5f, -.5f), floatArrayOf(.5f, -.5f, -.5f),
            floatArrayOf(.5f, .5f, -.5f), floatArrayOf(-.5f, .5f, -.5f),
            floatArrayOf(-.5f, -.5f, .5f), floatArrayOf(.5f, -.5f, .5f),
            floatArrayOf(.5f, .5f, .5f), floatArrayOf(-.5f, .5f, .5f),
        )
        val faces = arrayOf(intArrayOf(4, 5, 6, 7), intArrayOf(1, 0, 3, 2), intArrayOf(0, 4, 7, 3),
            intArrayOf(5, 1, 2, 6), intArrayOf(3, 7, 6, 2), intArrayOf(0, 1, 5, 4))
        val shades = floatArrayOf(.9f, .57f, .65f, .75f, 1f, .48f)
        val values = faces.flatMapIndexed { index, face ->
            listOf(face[0], face[1], face[2], face[0], face[2], face[3]).flatMap { corner ->
                vertices[corner].toList() + shades[index]
            }
        }
        return floats(*values.toFloatArray())
    }

    private fun floats(vararg values: Float): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(values)
            position(0)
        }
}
