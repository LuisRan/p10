package mx.p10.mobile

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException

class ArActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopPreview("Sesión pausada tras 90 segundos. Puedes comenzar de nuevo.") }
    private lateinit var surface: GLSurfaceView
    private lateinit var status: TextView
    private lateinit var start: Button
    private lateinit var rotate: Button
    private lateinit var renderer: ArRenderer
    private var session: Session? = null
    private var resumed = false
    private var requestedInstall = false
    private var waitingForInstall = false
    private var supportCheckPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderer = ArRenderer(intent.getIntExtra("tone", 0xfff5af63.toInt()), ::renderState)
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            setOnTouchListener { view, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val x = event.x
                    val y = event.y
                    queueEvent { renderer.tap(x, y) }
                    view.performClick()
                }
                true
            }
        }
        status = TextView(this).apply {
            text = "Comprueba compatibilidad para abrir la cámara."
            setTextColor(Color.WHITE)
            textSize = 17f
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        start = Button(this).apply { text = "Iniciar RA"; setOnClickListener { openPreview() } }
        rotate = Button(this).apply {
            text = "Girar satélite"
            isEnabled = false
            setOnClickListener { surface.queueEvent { renderer.rotate() } }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xdd101722.toInt())
            setPadding(24, 12, 24, 12)
            addView(status)
            addView(start)
            addView(rotate)
            addView(Button(this@ArActivity).apply { text = "Volver a la ficha"; setOnClickListener { finish() } })
        }
        setContentView(FrameLayout(this).apply {
            addView(surface, FrameLayout.LayoutParams(-1, -1))
            addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        })
        surface.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForInstall) {
            waitingForInstall = false
            openPreview()
        }
    }

    @Suppress("DEPRECATION")
    private fun openPreview() {
        if (resumed) return
        val availability = ArCoreApk.getInstance().checkAvailability(this)
        if (availability.isTransient) {
            status.text = "Comprobando compatibilidad RA…"
            if (!supportCheckPending) {
                supportCheckPending = true
                handler.postDelayed({
                    supportCheckPending = false
                    if (!isFinishing && !isDestroyed && hasWindowFocus()) openPreview()
                }, 750)
            }
            return
        }
        if (!availability.isSupported && availability != ArCoreApk.Availability.UNKNOWN_ERROR &&
            availability != ArCoreApk.Availability.UNKNOWN_TIMED_OUT) {
            status.text = "Este dispositivo no admite ARCore. Puedes volver a la ficha y compartirla."
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION)
            return
        }
        try {
            if (session == null) {
                when (ArCoreApk.getInstance().requestInstall(this, !requestedInstall)) {
                    ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                        requestedInstall = true
                        waitingForInstall = true
                        status.text = "Instala o actualiza Servicios de Google Play para RA."
                        return
                    }
                    ArCoreApk.InstallStatus.INSTALLED -> Unit
                }
                val created = Session(this)
                try {
                    created.configure(Config(created).apply {
                        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                        updateMode = Config.UpdateMode.BLOCKING
                    })
                    session = created
                } catch (error: Exception) {
                    created.close()
                    throw error
                }
            }
            val active = checkNotNull(session)
            active.setDisplayGeometry(windowManager.defaultDisplay.rotation, surface.width.coerceAtLeast(1), surface.height.coerceAtLeast(1))
            active.resume()
            renderer.attach(active, windowManager.defaultDisplay.rotation)
            resumed = true
            surface.onResume()
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            start.isEnabled = false
            status.text = "Escaneando. Mueve el móvil lentamente sobre una mesa."
            handler.postDelayed(timeout, 90_000)
        } catch (error: Exception) {
            Log.w("OrbitaAR", "Could not start AR session", error)
            session?.close()
            session = null
            status.text = when (error) {
                is UnavailableDeviceNotCompatibleException -> "Este dispositivo no admite ARCore."
                is UnavailableArcoreNotInstalledException, is UnavailableApkTooOldException,
                is UnavailableUserDeclinedInstallationException ->
                    "Instala o actualiza Servicios de Google Play para RA y vuelve a intentar."
                is UnavailableSdkTooOldException -> "Actualiza la aplicación para abrir la sesión RA."
                else -> "No se pudo iniciar la cámara RA. Verifica los servicios y vuelve a intentar."
            }
        }
    }

    private fun renderState(label: String, canRotate: Boolean, failed: Boolean) {
        runOnUiThread {
            if (!resumed) return@runOnUiThread
            if (failed) stopPreview(label)
            else {
                status.text = label
                rotate.isEnabled = canRotate
            }
        }
    }

    private fun stopPreview(label: String) {
        handler.removeCallbacks(timeout)
        if (resumed) {
            resumed = false
            surface.onPause()
            renderer.detach()
            session?.pause()
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        status.text = label
        start.isEnabled = true
        rotate.isEnabled = false
    }

    override fun onPause() {
        if (resumed) stopPreview("Sesión en pausa. Inicia RA para recuperar el seguimiento.")
        else handler.removeCallbacksAndMessages(null)
        supportCheckPending = false
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        session?.close()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode != CAMERA_PERMISSION) return
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) openPreview()
        else status.text = "Permiso de cámara rechazado. Puedes continuar con la ficha o habilitarlo en Ajustes."
    }

    private companion object {
        const val CAMERA_PERMISSION = 120
    }
}
