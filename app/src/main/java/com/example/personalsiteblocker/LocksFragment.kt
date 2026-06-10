package com.example.personalsiteblocker

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.personalsiteblocker.databinding.FragmentLocksBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class LocksFragment : Fragment() {
    private var _binding: FragmentLocksBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LocksViewModel by viewModels()
    private lateinit var devicePolicyManager: DevicePolicyManager
    private lateinit var componentName: ComponentName
    private val activeTimers = mutableMapOf<String, CountDownTimer>()
    private var pauseTimer: CountDownTimer? = null

    private data class LockTimerConfig(
        val prefKey: String,
        val button: MaterialButton,
        val statusTextView: TextView,
        @param:StringRes val statusStringResId: Int,
        val onTimerCleared: (() -> Unit)? = null
    )

    private val deviceAdminLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val message = getString(if (result.resultCode == Activity.RESULT_OK) R.string.toast_admin_granted else R.string.toast_admin_denied)
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        updateUninstallLockUi()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLocksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        devicePolicyManager = requireActivity().getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        componentName = ComponentName(requireContext(), MyDeviceAdminReceiver::class.java)

        setupHelpIcons()
        setupListeners()

        updateUninstallLockUi()
        restoreTimerStates()

        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStates()
        updateUninstallLockUi()
        restoreTimerStates()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.isTelegramBlockerActive.collect { isActive ->
                        updateToggleUi(isActive, binding.btnTelegramBlocker, binding.tvTelegramBlockerStatus, R.string.telegram_blocker_status)
                    }
                }
                launch {
                    viewModel.uiEvent.collect { message ->
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun setupHelpIcons() {
        binding.ivHelpBypass.setOnClickListener { showHelpDialog(getString(R.string.help_temp_bypass), getString(R.string.help_msg_temp_bypass)) }
        binding.ivHelpUninstall.setOnClickListener { showHelpDialog(getString(R.string.help_uninstall_lock), getString(R.string.help_msg_uninstall_lock)) }
        binding.ivHelpListLock.setOnClickListener { showHelpDialog(getString(R.string.help_list_lock), getString(R.string.help_msg_list_lock)) }
        binding.ivHelpSettingsLock.setOnClickListener { showHelpDialog(getString(R.string.help_settings_lock), getString(R.string.help_msg_settings_lock)) }
        binding.ivHelpTelegramChat.setOnClickListener { showHelpDialog(getString(R.string.help_telegram_chat), getString(R.string.help_msg_telegram_chat)) }
        binding.ivHelpTelegramApp.setOnClickListener { showHelpDialog(getString(R.string.help_telegram_app), getString(R.string.help_msg_telegram_app)) }
        binding.ivHelpRedditApp.setOnClickListener { showHelpDialog(getString(R.string.help_reddit_app), getString(R.string.help_msg_reddit_app)) }
        binding.ivHelpTwitterApp.setOnClickListener { showHelpDialog(getString(R.string.help_twitter_app), getString(R.string.help_msg_twitter_app)) }
    }

    private fun setupListeners() {
        binding.btnPauseDetection.setOnClickListener {
            val duration = 30.seconds.inWholeMilliseconds
            viewModel.triggerPauseDetection(duration)
            runPauseTimerUI(duration)
        }

        binding.btnUninstallLock.setOnClickListener {
            val isAdmin = devicePolicyManager.isAdminActive(componentName)
            if (isAdmin) {
                if (viewModel.canDisableUninstallLock()) {
                    devicePolicyManager.removeActiveAdmin(componentName)
                    viewLifecycleOwner.lifecycleScope.launch {
                        delay(300.milliseconds)
                        updateUninstallLockUi()
                    }
                }
            }
            else {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation))
                }
                deviceAdminLauncher.launch(intent)
            }
        }

        binding.btnTelegramBlocker.setOnClickListener {
            viewModel.toggleTelegramBlocker()
        }

        setupLockLauncher(binding.btnTempLock, Constants.Keys.LIST_LOCK_END, Constants.Intents.LOCK_TYPE_LIST, R.string.toast_timer_running)
        setupLockLauncher(binding.btnSettingsLock, Constants.Keys.SETTINGS_LOCK_END, Constants.Intents.LOCK_TYPE_SETTINGS, R.string.toast_settings_lock_active)
        setupLockLauncher(binding.btnTempTelegramLock, Constants.Keys.TEMP_TELEGRAM_LOCK_END, Constants.Intents.LOCK_TYPE_TELEGRAM, R.string.toast_telegram_locked)
        setupLockLauncher(binding.btnTempRedditLock, Constants.Keys.TEMP_REDDIT_LOCK_END, Constants.Intents.LOCK_TYPE_REDDIT, R.string.toast_reddit_locked)
        setupLockLauncher(binding.btnTempTwitterLock, Constants.Keys.TEMP_TWITTER_LOCK_END, Constants.Intents.LOCK_TYPE_TWITTER, R.string.toast_twitter_locked)
    }

    private fun setupLockLauncher(button: MaterialButton, prefKey: String, lockType: String, @StringRes toastMsg: Int) {
        button.setOnClickListener {
            if (activeTimers.containsKey(prefKey)) {
                Toast.makeText(requireContext(), getString(toastMsg), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(requireContext(), LockActivity::class.java).apply { putExtra(Constants.Intents.EXTRA_LOCK_TYPE, lockType) })
        }
    }

    private fun restoreTimerStates() {
        val currentTime = System.currentTimeMillis()

        val pauseEndTime = viewModel.getLockEndTime(Constants.Keys.PAUSE_DETECTION_END)
        if (pauseEndTime > currentTime) {
            runPauseTimerUI(pauseEndTime - currentTime)
        }
        else {
            binding.btnPauseDetection.isEnabled = true
            binding.btnPauseDetection.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.error_red))
            binding.btnPauseDetection.text = getString(R.string.btn_pause_detection)
        }

        val lockConfigs = listOf(
            LockTimerConfig(Constants.Keys.LIST_LOCK_END, binding.btnTempLock, binding.tvTempLockStatus, R.string.list_lock_status) {
                updateUninstallLockUi()
                updateToggleUi(viewModel.isTelegramBlockerActive.value, binding.btnTelegramBlocker, binding.tvTelegramBlockerStatus, R.string.telegram_blocker_status)
            },
            LockTimerConfig(Constants.Keys.SETTINGS_LOCK_END, binding.btnSettingsLock, binding.tvSettingsLockStatus, R.string.settings_lock_status),
            LockTimerConfig(Constants.Keys.TEMP_TELEGRAM_LOCK_END, binding.btnTempTelegramLock, binding.tvTempTelegramLockStatus, R.string.telegram_app_lock_status),
            LockTimerConfig(Constants.Keys.TEMP_REDDIT_LOCK_END, binding.btnTempRedditLock, binding.tvTempRedditLockStatus, R.string.reddit_app_lock_status),
            LockTimerConfig(Constants.Keys.TEMP_TWITTER_LOCK_END, binding.btnTempTwitterLock, binding.tvTempTwitterLockStatus, R.string.twitter_app_lock_status)
        )

        for (config in lockConfigs) {
            val endTime = viewModel.getLockEndTime(config.prefKey)
            if (endTime > currentTime) {
                startLockTimer(endTime - currentTime, config)
            }
            else {
                if (endTime > 0L)
                    viewModel.clearLockTimer(config.prefKey)
                config.statusTextView.text = getString(config.statusStringResId, getString(R.string.status_off))
                config.statusTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                config.button.isEnabled = true
                config.button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
                config.button.alpha = 1.0f
            }
        }
    }

    private fun startLockTimer(durationInMillis: Long, config: LockTimerConfig) {
        config.button.isEnabled = false
        config.button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
        config.button.alpha = 0.5f
        config.statusTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))

        activeTimers[config.prefKey]?.cancel()

        val timer = object : CountDownTimer(durationInMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val totalSeconds = millisUntilFinished / 1000
                val days = totalSeconds / (24 * 3600)
                val hours = (totalSeconds % (24 * 3600)) / 3600
                val minutes = (totalSeconds % 3600) / 60
                val seconds = totalSeconds % 60

                val statusOn = getString(R.string.status_on)
                val formattedTime = if (days > 0) {
                    "$statusOn (${String.format(Locale.getDefault(), "%dD:%02dH:%02dM", days, hours, minutes)})"
                }
                else {
                    "$statusOn (${String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)})"
                }
                config.statusTextView.text = getString(config.statusStringResId, formattedTime)
            }

            override fun onFinish() {
                config.button.isEnabled = true
                config.button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
                config.button.alpha = 1.0f
                config.statusTextView.text = getString(config.statusStringResId, getString(R.string.status_off))
                config.statusTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))

                viewModel.clearLockTimer(config.prefKey)
                activeTimers.remove(config.prefKey)
                config.onTimerCleared?.invoke()
            }
        }.start()

        activeTimers[config.prefKey] = timer
    }

    private fun runPauseTimerUI(durationInMillis: Long) {
        binding.btnPauseDetection.isEnabled = false
        binding.btnPauseDetection.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))

        pauseTimer?.cancel()
        pauseTimer = object : CountDownTimer(durationInMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsRemaining = millisUntilFinished / 1000
                binding.btnPauseDetection.text = getString(R.string.btn_pause_detection_counting, secondsRemaining)
            }
            override fun onFinish() {
                binding.btnPauseDetection.isEnabled = true
                binding.btnPauseDetection.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.error_red))
                binding.btnPauseDetection.text = getString(R.string.btn_pause_detection)

                viewModel.clearLockTimer(Constants.Keys.PAUSE_DETECTION_END)

                Toast.makeText(requireContext(), getString(R.string.toast_detection_reenabled), Toast.LENGTH_SHORT).show()
                pauseTimer = null
            }
        }.start()
    }

    private fun updateUninstallLockUi() {
        val isAdmin = devicePolicyManager.isAdminActive(componentName)
        updateToggleUi(isAdmin, binding.btnUninstallLock, binding.tvUninstallLockStatus, R.string.uninstall_lock_status)
    }

    private fun updateToggleUi(isActive: Boolean, button: MaterialButton, textView: TextView, @StringRes stringRes: Int) {
        val listLockActive = viewModel.isListLockActive()

        val statusText = getString(if (isActive) R.string.status_on else R.string.status_off)
        textView.text = getString(stringRes, statusText)

        if (isActive) {
            textView.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            button.text = getString(R.string.disable)
            button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            button.alpha = if (listLockActive) 0.5f else 1.0f
        }
        else {
            textView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            button.text = getString(R.string.enable)
            button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            button.alpha = 1.0f
        }
    }

    private fun showHelpDialog(title: String, message: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(getString(R.string.btn_got_it), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pauseTimer?.cancel()
        pauseTimer = null
        activeTimers.values.forEach { it.cancel() }
        activeTimers.clear()
        _binding = null
    }
}