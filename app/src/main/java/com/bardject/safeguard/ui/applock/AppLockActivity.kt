package com.bardject.safeguard.ui.applock

import android.os.Bundle
import android.os.CountDownTimer
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doOnTextChanged
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.databinding.ActivityAppLockBinding
import com.bardject.safeguard.ui.common.appLockPrefs
import com.bardject.safeguard.ui.common.showBiometricPrompt
import java.util.Locale

class AppLockActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAppLockBinding
    private lateinit var mode: Mode
    private lateinit var lockType: AppLockType
    private var firstEntry: String? = null
    private var cooldownTimer: CountDownTimer? = null
    private var autoUnlockLength = 0
    private var isRecovering = false
    private var hasBiometric = false
    private val typeName get() = resources.getStringArray(R.array.app_lock_type_options)[lockType.ordinal]

    private enum class Mode(val intentExtra: String) {
        UNLOCK(Constants.Intents.APP_LOCK_MODE_UNLOCK),
        VERIFY(Constants.Intents.APP_LOCK_MODE_VERIFY),
        SETUP(Constants.Intents.APP_LOCK_MODE_SETUP);

        companion object {
            fun fromIntent(extra: String?): Mode {
                return entries.find { it.intentExtra == extra } ?: UNLOCK
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppLockBinding.inflate(layoutInflater)
        setContentView(binding.root)

        mode = Mode.fromIntent(intent.getStringExtra(Constants.Intents.EXTRA_APP_LOCK_MODE))
        lockType = if (mode == Mode.SETUP)
            AppLockType.fromOrdinalSafe(intent.getIntExtra(Constants.Intents.EXTRA_APP_LOCK_TYPE, 0))
        else
            AppLockManager.getType(appLockPrefs())

        if (lockType == AppLockType.NONE) {
            finish()
            return
        }

        if (mode != Mode.SETUP && AppLockManager.isAutoUnlockEnabled(appLockPrefs()))
            autoUnlockLength = AppLockManager.getCredentialLength(appLockPrefs())

        ViewCompat.setOnApplyWindowInsetsListener(binding.svAppLockRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setupInput()
        setupListeners()
        updatePrompt()
        setupBiometrics(savedInstanceState == null)

        binding.btnAppLockRecovery.visibility = if (mode != Mode.SETUP && AppLockManager.hasRecoveryKeys(appLockPrefs())) View.VISIBLE else View.GONE
        updateRecoveryButton()

        val cooldown = AppLockManager.getCooldownMillis(appLockPrefs())
        if (mode != Mode.SETUP && cooldown > 0)
            startCooldown(cooldown)

        if (mode == Mode.UNLOCK) {
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isRecovering)
                        setRecovering(false)
                    else
                        finishAffinity()
                }
            })
        }
    }

    private fun setupInput() {
        val isPattern = lockType == AppLockType.PATTERN && !isRecovering
        binding.patternAppLock.visibility = if (isPattern) View.VISIBLE else View.GONE
        binding.etAppLockInput.visibility = if (isPattern) View.GONE else View.VISIBLE
        binding.btnAppLockConfirm.visibility = if (isPattern) View.GONE else View.VISIBLE
        binding.btnAppLockCancel.visibility = if (mode == Mode.UNLOCK) View.GONE else View.VISIBLE

        if (!isPattern) {
            binding.etAppLockInput.inputType = when {
                isRecovering -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                lockType == AppLockType.PIN -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            binding.etAppLockInput.requestFocus()
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
    }

    private fun setupListeners() {
        binding.btnAppLockConfirm.setOnClickListener {
            val input = binding.etAppLockInput.text.toString()
            if (input.isNotEmpty())
                onCredentialEntered(input)
        }

        binding.etAppLockInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                binding.btnAppLockConfirm.performClick()
                true
            }
            else
                false
        }

        binding.etAppLockInput.doOnTextChanged { text, _, _, _ ->
            binding.tvAppLockError.text = ""
            val typed = text?.toString().orEmpty()
            if (autoUnlockLength > 0 && !isRecovering && typed.length == autoUnlockLength)
                binding.etAppLockInput.post { onCredentialEntered(typed) }
        }

        binding.patternAppLock.onPatternComplete = { pattern ->
            onCredentialEntered(pattern.joinToString(""))
        }

        binding.btnAppLockBiometric.setOnClickListener { showBiometricPrompt { onVerified() } }

        binding.btnAppLockRecovery.setOnClickListener { setRecovering(!isRecovering) }

        binding.btnAppLockCancel.setOnClickListener { finish() }
    }

    private fun setupBiometrics(isFirstLaunch: Boolean) {
        val canUseBiometric = mode != Mode.SETUP &&
                AppLockManager.isBiometricEnabled(appLockPrefs()) &&
                AppLockManager.canUseBiometric(this)
        hasBiometric = canUseBiometric

        binding.btnAppLockBiometric.visibility = if (canUseBiometric) View.VISIBLE else View.GONE
        if (canUseBiometric && isFirstLaunch)
            showBiometricPrompt { onVerified() }
    }

    private fun onCredentialEntered(credential: String) {
        when {
            isRecovering -> handleRecovery(credential)
            mode == Mode.SETUP -> handleSetup(credential)
            else -> handleVerify(credential)
        }
    }

    private fun handleVerify(credential: String) {
        val prefs = appLockPrefs()
        if (AppLockManager.getCooldownMillis(prefs) == 0L && AppLockManager.verify(prefs, credential)) {
            onVerified()
            return
        }

        val cooldown = AppLockManager.getCooldownMillis(prefs)
        if (cooldown > 0) {
            clearInput(isError = true)
            startCooldown(cooldown)
        }
        else
            showError(getString(R.string.error_app_lock_wrong, typeName))
    }

    private fun handleRecovery(input: String) {
        val prefs = appLockPrefs()
        if (AppLockManager.getCooldownMillis(prefs) == 0L && AppLockManager.verifyRecoveryKey(prefs, input)) {
            AppLockManager.clear(prefs)
            showToast(getString(R.string.toast_app_lock_recovered))
            onVerified()
            return
        }

        val cooldown = AppLockManager.getCooldownMillis(prefs)
        if (cooldown > 0) {
            clearInput(isError = true)
            startCooldown(cooldown)
        }
        else
            showError(getString(R.string.error_recovery_key_wrong))
    }

    private fun setRecovering(recovering: Boolean) {
        isRecovering = recovering
        clearInput()
        setupInput()
        updatePrompt()
        updateRecoveryButton()
        binding.btnAppLockBiometric.visibility = if (hasBiometric && !recovering) View.VISIBLE else View.GONE
    }

    private fun updateRecoveryButton() {
        binding.btnAppLockRecovery.text = if (isRecovering)
            getString(R.string.btn_back_to_lock)
        else
            getString(R.string.btn_forgot_credential, typeName)
    }

    private fun handleSetup(credential: String) {
        val first = firstEntry
        when (first) {
            null -> {
                if (credential.length < lockType.minLength) {
                    showError(getHintText())
                    return
                }
                firstEntry = credential
                clearInput()
                updatePrompt()
            }
            credential -> {
                AppLockManager.setCredential(appLockPrefs(), lockType, credential)
                AppLockManager.unlock()
                showToast(getString(R.string.toast_app_lock_enabled))
                setResult(RESULT_OK)
                finish()
            }
            else -> {
                firstEntry = null
                showError(getString(R.string.error_app_lock_mismatch))
                updatePrompt()
            }
        }
    }

    private fun onVerified() {
        AppLockManager.unlock()
        setResult(RESULT_OK)
        finish()
    }

    private fun clearInput(isError: Boolean = false) {
        binding.etAppLockInput.text.clear()
        binding.tvAppLockError.text = ""
        if (isError)
            binding.patternAppLock.showError()
        else
            binding.patternAppLock.clear()
    }

    private fun startCooldown(millis: Long) {
        setInputEnabled(false)
        cooldownTimer?.cancel()
        cooldownTimer = object : CountDownTimer(millis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val totalSeconds = (millisUntilFinished + 999) / 1000
                val time = String.format(Locale.getDefault(), "%d:%02d", totalSeconds / 60, totalSeconds % 60)
                binding.tvAppLockError.text = getString(R.string.error_app_lock_cooldown, time)
            }

            override fun onFinish() {
                binding.tvAppLockError.text = ""
                setInputEnabled(true)
            }
        }.start()
    }

    private fun setInputEnabled(enabled: Boolean) {
        listOf(binding.etAppLockInput, binding.btnAppLockConfirm, binding.patternAppLock).forEach {
            it.isEnabled = enabled
            it.alpha = if (enabled) 1.0f else 0.5f
        }
        binding.btnAppLockConfirm.setBackgroundColor(ContextCompat.getColor(this, if (enabled) R.color.royal_purple else R.color.surface_light))
        binding.btnAppLockConfirm.setTextColor(ContextCompat.getColor(this, if (enabled) R.color.text_on_accent else R.color.text_primary))
    }

    private fun showError(message: String) {
        clearInput(isError = true)
        binding.tvAppLockError.text = message
    }

    private fun updatePrompt() {
        binding.tvAppLockTitle.text = when {
            isRecovering -> getString(R.string.app_lock_recovery_title)
            mode != Mode.SETUP -> getString(R.string.app_lock_enter, typeName)
            firstEntry == null -> getString(R.string.app_lock_set, typeName)
            else -> getString(R.string.app_lock_confirm, typeName)
        }
        binding.tvAppLockHint.text = when {
            isRecovering -> getString(R.string.app_lock_recovery_hint)
            mode == Mode.SETUP && firstEntry == null -> getHintText()
            else -> ""
        }
    }

    private fun getHintText(): String {
        val hintRes = when (lockType) {
            AppLockType.PIN -> R.string.app_lock_hint_pin
            AppLockType.PASSWORD -> R.string.app_lock_hint_password
            else -> R.string.app_lock_hint_pattern
        }
        return getString(hintRes, lockType.minLength)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        cooldownTimer?.cancel()
    }
}