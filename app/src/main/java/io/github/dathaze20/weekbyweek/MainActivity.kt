package io.github.dathaze20.weekbyweek

import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import io.github.dathaze20.weekbyweek.ui.AppRoot
import io.github.dathaze20.weekbyweek.ui.AppViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(type: Class<T>): T = AppViewModel(application as App) as T
        }
    }
    private var leftAt = 0L
    private var proving = false
    private var proved: (() -> Unit)? = null
    private val pin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { proving = false; if (it.resultCode == RESULT_OK) proved?.invoke(); proved = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRoot(vm, ::unlock) }
        lifecycleScope.launch {
            vm.data.filterNotNull().collect { data ->
                if (data.settings.appLock) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                // Someone who has the app open and turns the lock on is already in.
                if (vm.locked == null) vm.locked = data.settings.appLock
            }
        }
        if (savedInstanceState == null) lifecycleScope.launch { vm.data.filterNotNull().first(); vm.handle(intent); vm.checkForUpdate(quiet = true) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); vm.handle(intent) }

    override fun onStart() {
        super.onStart()
        vm.refreshClock()
        if (vm.data.value?.settings?.appLock == true && leftAt > 0 && !proving && SystemClock.elapsedRealtime() - leftAt > LOCK_AFTER_MS) vm.locked = true
        lifecycleScope.launch { vm.data.filterNotNull().first(); vm.syncHealth() }
    }

    override fun onResume() { super.onResume(); vm.refreshClock() }
    override fun onStop() { super.onStop(); leftAt = SystemClock.elapsedRealtime() }

    private fun unlock() {
        // A phone whose own lock was removed has nothing to check against. Locking the person out of their log would be worse.
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) { vm.locked = false; return }
        prove("Unlock Week by Week") { vm.locked = false }
    }

    /** Fingerprint, face or the phone's own PIN. [then] runs only after it succeeds. */
    fun prove(title: String, then: () -> Unit) {
        if (proving) return
        proving = true
        if (Build.VERSION.SDK_INT < 30) {
            @Suppress("DEPRECATION") val ask = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null)
            if (ask == null) { proving = false; then() } else { proved = then; pin.launch(ask) }
            return
        }
        BiometricPrompt.Builder(this).setTitle(title).setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { proving = false; then() }
                override fun onAuthenticationError(code: Int, message: CharSequence?) { proving = false }
            })
    }

    private companion object { const val LOCK_AFTER_MS = 30_000L }
}
