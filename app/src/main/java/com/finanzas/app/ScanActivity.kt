package com.finanzas.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

/** Escanear factura: foto o archivo -> lectura automática -> confirmar -> se registra como gasto con la factura adjunta. */
class ScanActivity : ComponentActivity() {
    private val photoFile by lazy { File(cacheDir, "scan.jpg") }
    private val attachTo by lazy { intent.getLongExtra("attachTo", 0L) }
    private var stage by mutableStateOf("choose")
    private var parsed by mutableStateOf(Invoice.empty())
    private var attachment by mutableStateOf<String?>(null)
    private var note by mutableStateOf<String?>(null)

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            stage = "busy"
            Thread {
                val bmp = try { decodeBytes(photoFile.readBytes()) } catch (e: Exception) { null }
                runOnUiThread { handleBitmap(bmp) }
            }.start()
        } else finish()
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) finish() else {
            stage = "busy"
            Thread {
                val bmp = try { loadUri(uri) } catch (e: Exception) { null }
                runOnUiThread { handleBitmap(bmp) }
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = Repo(AppDb.get(this))
        setContent {
            FinanzasTheme {
                val accounts by repo.dao.accounts().collectAsState(initial = emptyList())
                val recurrings by repo.dao.recurrings().collectAsState(initial = emptyList())
                val txs by repo.dao.txs().collectAsState(initial = emptyList())
                val goals by repo.dao.goals().collectAsState(initial = emptyList())
                when (stage) {
                    "choose" -> AlertDialog(
                        onDismissRequest = { finish() },
                        title = { Text("Escanear factura") },
                        text = { Text("La app lee el total, el comercio y la fecha. Tú confirmas antes de guardar, y se registra como gasto, descontándolo de tu dinero disponible.") },
                        confirmButton = {
                            TextButton(onClick = {
                                photoFile.delete()
                                val uri = FileProvider.getUriForFile(this@ScanActivity, "com.finanzas.app.fileprovider", photoFile)
                                takePicture.launch(uri)
                            }) { Text("Tomar foto") }
                        },
                        dismissButton = { TextButton(onClick = { pickFile.launch(arrayOf("image/*", "application/pdf")) }) { Text("Elegir imagen o PDF") } }
                    )
                    "busy" -> AlertDialog(
                        onDismissRequest = {},
                        title = { Text("Leyendo factura…") },
                        text = { CircularProgressIndicator() },
                        confirmButton = {}
                    )
                    else -> if (attachTo != 0L) {
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            repo.setAttachment(attachTo, attachment)
                            FinanzasWidget.refreshAll(applicationContext)
                            android.widget.Toast.makeText(applicationContext, "Factura adjuntada al movimiento", android.widget.Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    } else if (accounts.isNotEmpty()) {
                        val s = summary(accounts, txs, goals, recurrings, Payday.daysLeft(Payday.freq(applicationContext)))
                        val desc = parsed.merchant + (parsed.dateMillis?.let { " (factura del ${dateLabel(it)})" } ?: "")
                        AddDialog(accounts, expenseCategories(txs, recurrings), incomeCategories(txs), "EXPENSE",
                            initialAmount = parsed.amount, initialCategory = parsed.category, initialDesc = desc,
                            title = "Confirma la factura", note = note, hint = spendHints(s, Limits.get(applicationContext), txs),
                            onDismiss = { attachment?.let { File(it).delete() }; finish() }
                        ) { type, amount, cat, acc, d ->
                            lifecycleScope.launch {
                                val msg = repo.addTx(type, amount, cat, acc, d, attachment)
                                limitAlert(Limits.get(applicationContext), txs, cat.trim().ifBlank { "Otros" }, amount)?.let { android.widget.Toast.makeText(applicationContext, it, android.widget.Toast.LENGTH_LONG).show() }
                                FinanzasWidget.refreshAll(applicationContext)
                                if (msg != null) android.widget.Toast.makeText(applicationContext, msg, android.widget.Toast.LENGTH_LONG).show()
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleBitmap(bmp: Bitmap?) {
        if (bmp == null) {
            note = "No se pudo abrir el archivo. Completa los datos a mano."
            parsed = Invoice.empty(); stage = "form"; return
        }
        attachment = saveReceipt(bmp)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { t ->
                val p = Invoice.parse(t.text)
                parsed = p
                note = if (p.amount > 0) "Revisa que el valor y la categoría sean correctos." else "No pude leer el total; escríbelo tú."
                stage = "form"
            }
            .addOnFailureListener {
                parsed = Invoice.empty()
                note = "No se pudo leer el texto. Completa los datos a mano."
                stage = "form"
            }
    }

    private fun saveReceipt(bmp: Bitmap): String {
        val dir = File(filesDir, "receipts").apply { mkdirs() }
        val f = File(dir, "${System.currentTimeMillis()}.jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return f.path
    }

    private fun sample(w: Int, h: Int): Int {
        var s = 1
        val m = maxOf(w, h)
        while (m / s > 2000) s *= 2
        return s
    }

    private fun decodeBytes(b: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight) }) ?: return null
        val deg = try {
            when (ExifInterface(ByteArrayInputStream(b)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }
        if (deg == 0f) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    }

    private fun loadUri(uri: Uri): Bitmap? {
        val mime = contentResolver.getType(uri) ?: ""
        if (mime.contains("pdf")) return renderPdf(uri)
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return decodeBytes(bytes)
    }

    private fun renderPdf(uri: Uri): Bitmap? {
        val pfd = contentResolver.openFileDescriptor(uri, "r") ?: return null
        try {
            val renderer = PdfRenderer(pfd)
            try {
                val page = renderer.openPage(0)
                try {
                    val w = 1600
                    val h = (page.height * w.toFloat() / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                } finally { page.close() }
            } finally { renderer.close() }
        } finally { pfd.close() }
    }
}
