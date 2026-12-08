package com.finanzas.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    private val vm: FinanzasViewModel by viewModels()
    private var locked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (Security.hasPin(this)) locked = true
    }
}
