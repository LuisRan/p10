package mx.p10.tv

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import mx.p10.ExchangeApi
import mx.p10.Exhibit
import mx.p10.HttpFailure
import java.util.concurrent.Executors

class TvActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val poll = Runnable { refresh() }
    private val settings by lazy { getSharedPreferences("orbita", MODE_PRIVATE) }
    private var generation = 0
    private var visible = false
    private var fetching = false
    private var current: Exhibit? = null
    private var detailsDialog: AlertDialog? = null
    private lateinit var card: LinearLayout
    private lateinit var title: TextView
    private lateinit var description: TextView
    private lateinit var status: TextView
    private lateinit var consult: Button
    private lateinit var details: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(44), dp(24), dp(44), dp(24))
        }
        val sidebar = column()
        sidebar.addView(text("Órbita QR TV", 31, Color.WHITE, true))
        status = text("Conectando…", 16, 0xffb8c6d9.toInt()).apply {
            setPadding(0, dp(12), 0, dp(14))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        sidebar.addView(status)
        consult = button("Actualizar", ::manualRefresh)
        details = button("Detalles de la ficha", ::showDetails)
        val configure = button("Configurar conexión", ::configure)
        sidebar.addView(consult)
        sidebar.addView(details)
        sidebar.addView(configure)
        layout.addView(sidebar, LinearLayout.LayoutParams(0, -2, 2f))

        card = column().apply {
            setPadding(dp(32), dp(28), dp(32), dp(28))
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(210)
        }
        title = text("", 38, Color.BLACK, true)
        description = text("", 20, Color.BLACK).apply { setPadding(0, dp(9), 0, 0) }
        card.addView(title)
        card.addView(description)
        layout.addView(card, LinearLayout.LayoutParams(0, -2, 3f).apply { leftMargin = dp(26) })
        setContentView(layout)
        showCard(null)
        consult.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        visible = true
        manualRefresh()
    }

    override fun onStop() {
        visible = false
        generation++
        fetching = false
        handler.removeCallbacks(poll)
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun manualRefresh() {
        handler.removeCallbacks(poll)
        if (!fetching) {
            status.text = "Consultando selección…"
            refresh()
        }
    }

    private fun refresh() {
        if (!visible || fetching) return
        val token = settings.getString("token", "").orEmpty()
        if (token.isEmpty()) {
            status.text = "Configura el token de visor para conectarte."
            return
        }
        val endpoint = settings.getString("endpoint", "http://10.0.2.2:8080").orEmpty()
        val request = ++generation
        fetching = true
        worker.execute {
            val result = runCatching { ExchangeApi(endpoint, token).selection() }
            runOnUiThread {
                if (!visible || isDestroyed || generation != request) return@runOnUiThread
                fetching = false
                result.onSuccess { selection ->
                    showCard(selection.exhibit)
                    status.text = if (selection.exhibit == null) "Conectado · esperando al móvil"
                    else "Sincronizado · versión ${selection.version}"
                }.onFailure { error ->
                    showCard(null)
                    status.text = if ((error as? HttpFailure)?.status in listOf(401, 403)) {
                        "Sin autorización. Revisa el token de visor."
                    } else {
                        "Conexión interrumpida. Reintentando…"
                    }
                }
                handler.postDelayed(poll, if (result.isSuccess) 2500 else 5000)
            }
        }
    }

    private fun showCard(exhibit: Exhibit?) {
        if (exhibit != current) detailsDialog?.dismiss()
        current = exhibit
        title.text = exhibit?.title ?: "En espera"
        description.text = exhibit?.description ?: "Envía una ficha desde Órbita QR en tu móvil."
        val tone = runCatching { Color.parseColor(exhibit?.color ?: "#BDD1EB") }.getOrDefault(0xffbdd1eb.toInt())
        card.background = shape(tone)
        if (exhibit == null && details.hasFocus()) consult.requestFocus()
        details.isEnabled = exhibit != null
    }

    private fun showDetails() {
        val exhibit = current ?: return
        detailsDialog = AlertDialog.Builder(this)
            .setTitle(exhibit.title)
            .setMessage(exhibit.description + "\n\nCódigo para el móvil: " + mx.p10.ContentContract.encodeQr(exhibit.id))
            .setPositiveButton("Volver", null)
            .show()
        detailsDialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
    }

    private fun configure() {
        val endpoint = EditText(this).apply {
            hint = "URL del servicio"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setText(settings.getString("endpoint", "http://10.0.2.2:8080"))
        }
        val token = EditText(this).apply {
            hint = "Token de visor"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
            setText(settings.getString("token", ""))
        }
        val fields = column().apply { setPadding(dp(20), 0, dp(20), 0); addView(endpoint); addView(token) }
        AlertDialog.Builder(this).setTitle("Configurar conexión").setView(fields)
            .setPositiveButton("Guardar") { _, _ ->
                generation++
                fetching = false
                settings.edit().putString("endpoint", endpoint.text.toString().trim())
                    .putString("token", token.text.toString().trim()).apply()
                showCard(null)
                manualRefresh()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun text(label: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = label
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun shape(fill: Int, line: Int = fill) = GradientDrawable().apply {
        cornerRadius = dp(14).toFloat()
        setColor(fill)
        setStroke(dp(2), line)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(16), 0)
        setTextColor(Color.WHITE)
        textSize = 16f
        layoutParams = LinearLayout.LayoutParams(-1, dp(47)).apply { topMargin = dp(7) }
        background = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), shape(0xff1b2430.toInt()))
            addState(intArrayOf(android.R.attr.state_focused), shape(0xff394e69.toInt(), 0xfff5af63.toInt()))
            addState(intArrayOf(), shape(0xff27374a.toInt()))
        }
        isFocusable = true
        setOnClickListener { action() }
    }
}
