package com.finanzas.app

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.util.UUID

object Security {
    private fun prefs(c: Context) = c.getSharedPreferences("sec", Context.MODE_PRIVATE)

    fun hasPin(c: Context): Boolean = prefs(c).contains("hash")

    private fun hash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun setPin(c: Context, pin: String) {
        val salt = UUID.randomUUID().toString()
        prefs(c).edit().putString("salt", salt).putString("hash", hash(pin, salt)).apply()
    }

    fun check(c: Context, pin: String): Boolean {
        val p = prefs(c)
        val salt = p.getString("salt", null) ?: return false
        return hash(pin, salt) == p.getString("hash", null)
    }

    fun clear(c: Context) { prefs(c).edit().clear().apply() }

    /** Milisegundos que la app puede estar en segundo plano antes de pedir el PIN otra vez (0 = siempre). */
    fun lockDelay(c: Context): Long = prefs(c).getLong("lockDelay", 0L)
    fun setLockDelay(c: Context, ms: Long) { prefs(c).edit().putLong("lockDelay", ms).apply() }

    fun biometric(activity: FragmentActivity, onOk: () -> Unit) {
        val bm = BiometricManager.from(activity)
        if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) != BiometricManager.BIOMETRIC_SUCCESS) return
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Desbloquear Finanzas")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setNegativeButtonText("Usar PIN")
            .build()
        prompt.authenticate(info)
    }
}
