package com.bardject.safeguard.ui.locks

import android.os.Bundle
import android.widget.NumberPicker
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.ActivityLockBinding
import com.bardject.safeguard.service.AccessibilityGuardService
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.common.isSamsungGuardEnabled
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class LockActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLockBinding
    private lateinit var lockConfig: LockConfig
    private var customPrefKey: String = ""
    private var customLockName: String = ""
    private enum class LockConfig(
        val intentExtra: String,
        @param:StringRes val titleRes: Int,
        @param:StringRes val buttonRes: Int,
        @param:StringRes val dialogMsgRes: Int,
        @param:StringRes val toastRes: Int,
        val prefKey: String
    ) {
        SETTINGS(Constants.Intents.LOCK_TYPE_SETTINGS, R.string.setting_lock_duration, R.string.btn_lock_settings, R.string.dialog_msg_confirm, R.string.toast_settings_locked, Constants.Keys.SETTINGS_LOCK_END),
        LIST(Constants.Intents.LOCK_TYPE_LIST, R.string.list_lock_duration, R.string.btn_lock_list, R.string.dialog_msg_confirm_list, R.string.toast_list_locked, Constants.Keys.LIST_LOCK_END),
        TELEGRAM(Constants.Intents.LOCK_TYPE_TELEGRAM, R.string.telegram_lock_duration, R.string.btn_lock_telegram, R.string.dialog_msg_confirm_telegram, R.string.toast_telegram_app_locked, Constants.Keys.TEMP_TELEGRAM_LOCK_END),
        REDDIT(Constants.Intents.LOCK_TYPE_REDDIT, R.string.reddit_lock_duration, R.string.btn_lock_reddit, R.string.dialog_msg_confirm_reddit, R.string.toast_reddit_app_locked, Constants.Keys.TEMP_REDDIT_LOCK_END),
        TWITTER(Constants.Intents.LOCK_TYPE_TWITTER, R.string.twitter_lock_duration, R.string.btn_lock_twitter, R.string.dialog_msg_confirm_twitter, R.string.toast_twitter_app_locked, Constants.Keys.TEMP_TWITTER_LOCK_END),
        CUSTOM(Constants.Intents.LOCK_TYPE_CUSTOM, R.string.custom_lock_duration_title, R.string.btn_lock_custom, R.string.dialog_msg_confirm_custom, R.string.toast_custom_app_locked, "");

        companion object {
            fun fromIntent(extra: String?): LockConfig {
                return entries.find { it.intentExtra == extra } ?: SETTINGS
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        setContentView(binding.root)


        val lockTypeExtra = intent.getStringExtra(Constants.Intents.EXTRA_LOCK_TYPE)
        lockConfig = LockConfig.fromIntent(lockTypeExtra)


        if (lockConfig == LockConfig.CUSTOM) {
            customLockName = intent.getStringExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_NAME) ?: "Lock"
            customPrefKey = intent.getStringExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_PREF_KEY) ?: ""
            binding.tvLockTitle.text = getString(R.string.custom_lock_duration_title)
            binding.btnConfirmLock.text = getString(R.string.btn_lock_custom)
        }
        else {
            binding.tvLockTitle.text = getString(lockConfig.titleRes)
            binding.btnConfirmLock.text = getString(lockConfig.buttonRes)
        }

        setupPickers()

        binding.btnCancel.setOnClickListener { finish() }

        binding.btnConfirmLock.setOnClickListener {
            val totalMillis = calculateTotalMillis()
            if (totalMillis == 0L) {
                Toast.makeText(this, getString(R.string.toast_select_duration), Toast.LENGTH_SHORT).show()
            }
            else {
                showConfirmationDialog(totalMillis)
            }
        }
    }

    private fun setupPickers() {
        val prefs = blockerPrefs()
        binding.npDays.apply { minValue = 0; maxValue = 30; value = prefs.getInt(Constants.Keys.DEFAULT_LOCK_DAYS, 0) }
        binding.npHours.apply { minValue = 0; maxValue = 23; value = prefs.getInt(Constants.Keys.DEFAULT_LOCK_HOURS, 1) }
        binding.npMinutes.apply { minValue = 0; maxValue = 59; value = prefs.getInt(Constants.Keys.DEFAULT_LOCK_MINUTES, 0) }

        val listener = NumberPicker.OnValueChangeListener { _, _, _ -> updatePreviewText() }
        binding.npDays.setOnValueChangedListener(listener)
        binding.npHours.setOnValueChangedListener(listener)
        binding.npMinutes.setOnValueChangedListener(listener)
        updatePreviewText()
    }

    private fun updatePreviewText() {
        val d = binding.npDays.value
        val h = binding.npHours.value
        val m = binding.npMinutes.value
        binding.tvPreviewTime.text = getString(R.string.fmt_lock_duration, d, h, m)
    }

    private fun calculateTotalMillis(): Long {
        val d = binding.npDays.value.days
        val h = binding.npHours.value.hours
        val m = binding.npMinutes.value.minutes
        return (d + h + m).inWholeMilliseconds
    }

    private fun showConfirmationDialog(duration: Long) {
        val timeString = binding.tvPreviewTime.text.toString()
        val message = if (lockConfig == LockConfig.CUSTOM) { getString(R.string.dialog_msg_confirm_custom, customLockName, timeString) } else { getString(lockConfig.dialogMsgRes, timeString) }

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dialog_title_confirm))
            .setMessage(message)
            .setPositiveButton(binding.btnConfirmLock.text) { _, _ ->
                applyLock(duration)
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    private fun applyLock(duration: Long) {
        val endTime = System.currentTimeMillis() + duration
        val actualPrefKey = if (lockConfig == LockConfig.CUSTOM) customPrefKey else lockConfig.prefKey
        val toastMessage = if (lockConfig == LockConfig.CUSTOM) {
            getString(R.string.toast_custom_app_locked, customLockName)
        }
        else {
            getString(lockConfig.toastRes)
        }

        blockerPrefs().edit {
            putLong(actualPrefKey, endTime)
        }

        // TODO(samsung-olaf): temporary Samsung workaround
        if (lockConfig == LockConfig.SETTINGS && isSamsungGuardEnabled()) {
            blockerPrefs().edit {
                remove(Constants.Keys.GUARD_WATCH_ACCESSIBILITY)
                remove(Constants.Keys.GUARD_WATCH_OVERLAY)
            }
            AccessibilityGuardService.start(this)
        }
    }
}