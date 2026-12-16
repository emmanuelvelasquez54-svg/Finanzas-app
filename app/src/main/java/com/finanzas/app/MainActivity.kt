package com.finanzas.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    private val vm: FinanzasViewModel by viewModels()
    private var locked by mutableStateOf(false)
    private var crash by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        Payday.load(this)
        Limits.load(this)
        crash = CrashLog.read(this)
        locked = Security.hasPin(this)
        setContent {
            FinanzasTheme {
                if (locked) {
                    LockScreen(
                        onPin = { pin -> if (Security.check(this, pin)) { locked = false; true } else false },
                        onBiometric = { Security.biometric(this) { locked = false } }
                    )
                } else {
                    FinanzasApp(vm)
                }
                crash?.let { trace ->
                    AlertDialog(
                        onDismissRequest = { CrashLog.clear(this); crash = null },
                        title = { Text("La app se cerró la última vez") },
                        text = {
                            androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
                                Text("Copia este texto y envíalo para poder corregirlo:", fontSize = 12.sp)
                                Text(trace, fontSize = 10.sp)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("error", trace))
                                Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
                            }) { Text("Copiar") }
                        },
                        dismissButton = { TextButton(onClick = { CrashLog.clear(this); crash = null }) { Text("Cerrar") } }
                    )
                }
            }
        }
    }

    private var stoppedAt = 0L

    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0L && Security.hasPin(this) &&
            SystemClock.elapsedRealtime() - stoppedAt >= Security.lockDelay(this)) locked = true
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }
}
