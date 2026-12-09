package mx.p10.mobile

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import mx.p10.ContentContract
import mx.p10.ExchangeApi
import mx.p10.Exhibit
import mx.p10.HttpFailure
import mx.p10.OfflineCatalog
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val work = Executors.newSingleThreadExecutor()
    private val preferences by lazy { getSharedPreferences("orbita", MODE_PRIVATE) }
    private var exhibit = OfflineCatalog.starter
    private var lastPayload = ContentContract.encodeQr(exhibit.id)
    private var operation = 0
    private var filtered = false
    private lateinit var panel: LinearLayout
    private lateinit var title: TextView
    private lateinit var description: TextView
    private lateinit var status: TextView
    private lateinit var retry: Button
    private lateinit var share: Button
    private var retryAction: (() -> Unit)? = null

    private val scan = registerForActivityResult(ScanContract()) { result ->
        result.contents?.let(::select)
    }
    private val openImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { image ->
        image?.let(::readQrImage)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = column().apply { setPadding(dp(22), dp(24), dp(22), dp(32)) }
        setContentView(ScrollView(this).apply { addView(screen) })
        screen.addView(text("Órbita QR", 38, Color.WHITE, true))
        screen.addView(text("Explora y comparte una ficha del espacio.", 16, 0xffb8c6d9.toInt()))
        panel = column().apply { setPadding(dp(18), dp(16), dp(18), dp(18)) }
        screen.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        title = text("", 27, Color.BLACK, true)
        description = text("", 16, Color.BLACK)
        panel.addView(title)
        panel.addView(description)
        panel.addView(button("Alternar filtro frío") {
            filtered = !filtered
            updateExhibit()
        })
        status = text("Ficha solar disponible sin conexión.", 15, 0xffcad8e9.toInt()).apply {
            setPadding(0, dp(14), 0, dp(4))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        screen.addView(status)
        retry = button("Reintentar") { retryAction?.invoke() }.apply { visibility = View.GONE }
        screen.addView(retry)
        screen.addView(button("Generar QR de esta ficha", ::showQr))
        screen.addView(button("Escanear QR con cámara") {
            scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Centra el QR en el recuadro").setBeepEnabled(false))
        })
        screen.addView(button("Leer QR desde imagen") {
            openImage.launch(arrayOf("image/*"))
        })
        screen.addView(button("Ingresar código de ficha", ::enterCode))
        screen.addView(button("Abrir realidad aumentada") {
            startActivity(Intent(this, ArActivity::class.java).putExtra("tone", exhibitTone()))
        })
        share = button("Enviar ficha a Android TV", ::publish)
        screen.addView(share)
        screen.addView(button("Configurar conexión", ::configure))
        updateExhibit()
    }

    private fun exhibitTone() = if (filtered) 0xffbfd7ff.toInt()
        else runCatching { Color.parseColor(exhibit.color) }.getOrDefault(0xfff5af63.toInt())

    private fun updateExhibit() {
        panel.background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(exhibitTone())
        }
        title.text = exhibit.title
        description.text = exhibit.description
    }

    private fun showQr() {
        val payload = ContentContract.encodeQr(exhibit.id)
        val image = ImageView(this).apply {
            setImageBitmap(QrImages.generate(payload))
            adjustViewBounds = true
            contentDescription = "QR de ${exhibit.title}"
        }
        val body = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), 0, dp(18), dp(12))
            addView(image, LinearLayout.LayoutParams(dp(230), dp(230)))
            addView(text(payload, 15, Color.WHITE))
        }
        AlertDialog.Builder(this).setTitle("QR de ${exhibit.title}").setView(body)
            .setPositiveButton("Cerrar", null).show()
    }

    private fun enterCode() {
        val input = EditText(this).apply { hint = "p10:v1:lunar"; setSingleLine() }
        AlertDialog.Builder(this).setTitle("Código de ficha").setView(input)
            .setPositiveButton("Consultar") { _, _ -> select(input.text.toString()) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun configure() {
        val endpoint = EditText(this).apply {
            hint = "https://api.example.org"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(preferences.getString("endpoint", "http://10.0.2.2:8080"))
        }
        val token = EditText(this).apply {
            hint = "Token de presentador"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(preferences.getString("token", ""))
        }
        val fields = column().apply { setPadding(dp(18), 0, dp(18), 0); addView(endpoint); addView(token) }
        AlertDialog.Builder(this).setTitle("Conexión al servicio").setView(fields)
            .setPositiveButton("Guardar") { _, _ ->
                ++operation
                preferences.edit().putString("endpoint", endpoint.text.toString().trim())
                    .putString("token", token.text.toString().trim()).apply()
                message("Conexión guardada.")
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun api() = ExchangeApi(
        preferences.getString("endpoint", "http://10.0.2.2:8080").orEmpty(),
        preferences.getString("token", "").orEmpty(),
    )

    private fun select(payload: String) {
        val request = ++operation
        val id = ContentContract.parseQr(payload)
        if (id == null) {
            message("QR inválido. Usa un código de Órbita QR versión 1.")
            return
        }
        lastPayload = payload
        message("Consultando ficha…")
        work.execute {
            val result = runCatching { api().exhibit(id) }
            runOnUiThread {
                if (request != operation || isDestroyed) return@runOnUiThread
                result.onSuccess {
                    exhibit = it
                    updateExhibit()
                    message("Ficha consultada en el servicio.")
                }.onFailure { error ->
                    if (id == OfflineCatalog.starter.id && error !is HttpFailure) {
                        exhibit = OfflineCatalog.starter
                        updateExhibit()
                        message("Sin conexión al servicio. Mostrando ficha solar local.") { select(lastPayload) }
                    } else {
                        message(errorLabel(error)) { select(lastPayload) }
                    }
                }
            }
        }
    }

    private fun publish() {
        if (!share.isEnabled) return
        share.isEnabled = false
        val request = ++operation
        val id = exhibit.id
        message("Enviando ficha…")
        work.execute {
            val result = runCatching { api().publish(id) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                share.isEnabled = true
                if (request != operation) return@runOnUiThread
                result.onSuccess { message("Ficha enviada a la TV. Versión ${it.version}.") }
                    .onFailure { message(errorLabel(it), ::publish) }
            }
        }
    }

    private fun errorLabel(error: Throwable) = when ((error as? HttpFailure)?.status) {
        401, 403 -> "Cuenta sin autorización. Revisa el token."
        404 -> "La ficha solicitada no existe."
        409 -> "La selección cambió. Reintenta para actualizar."
        else -> "No se pudo conectar. Revisa la conexión y vuelve a intentar."
    }

    private fun message(label: String, action: (() -> Unit)? = null) {
        status.text = label
        retryAction = action
        retry.visibility = if (action == null) View.GONE else View.VISIBLE
    }

    private fun readQrImage(image: Uri) {
        val request = ++operation
        work.execute {
            val result = runCatching {
                val source = ImageDecoder.createSource(contentResolver, image)
                QrImages.decode(ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maximumSide = maxOf(info.size.width, info.size.height)
                    decoder.setTargetSampleSize((maximumSide / 1200).coerceAtLeast(1))
                })
            }
            runOnUiThread {
                if (request != operation || isDestroyed) return@runOnUiThread
                result.onSuccess(::select).onFailure { message("No se encontró un QR legible en la imagen.") }
            }
        }
    }

    override fun onDestroy() {
        work.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }
}
