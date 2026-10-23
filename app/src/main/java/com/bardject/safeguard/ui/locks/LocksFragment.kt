package com.bardject.safeguard.ui.locks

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
import android.widget.ImageView
import android.widget.LinearLayout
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
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentLocksBinding
import com.bardject.safeguard.databinding.ItemCustomLockRowBinding
import com.bardject.safeguard.receiver.MyDeviceAdminReceiver
import com.bardject.safeguard.ui.common.showHelpDialog
import com.bardject.safeguard.ui.common.showToast
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class LocksFragment : Fragment() {

    companion object {
        private const val PAUSE_DETECTION_SECONDS = 30
    }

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
        val customStatusLabel: String? = null,
        val onTimerCleared: (() -> Unit)? = null
    )

    private data class DefaultLock(
        val prefKey: String,
        @param:StringRes val nameRes: Int,
        val divider: View,
        val row: View,
        val deleteIcon: ImageView
    )

    private val defaultLocks get() = listOf(
        DefaultLock(Constants.Keys.TEMP_TELEGRAM_LOCK_END, R.string.lock_name_telegram, binding.dividerTelegramLock, binding.rowTelegramLock, binding.ivDeleteTelegramLock),
        DefaultLock(Constants.Keys.TEMP_REDDIT_LOCK_END, R.string.lock_name_reddit, binding.dividerRedditLock, binding.rowRedditLock, binding.ivDeleteRedditLock),
        DefaultLock(Constants.Keys.TEMP_TWITTER_LOCK_END, R.string.lock_name_twitter, binding.dividerTwitterLock, binding.rowTwitterLock, binding.ivDeleteTwitterLock)
    )

    private val deviceAdminLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val message = getString(if (result.resultCode == Activity.RESULT_OK) R.string.toast_admin_granted else R.string.toast_admin_denied)
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

        // TODO(samsung-olaf): temporary Samsung workaround
        if (result.resultCode == Activity.RESULT_OK)
            viewModel.setUninstallLockEnabled(true)

        updateUninstallLockUi()
    }

    private val addCustomLockLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val name = result.data?.getStringExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_NAME) ?: return@registerForActivityResult
            val packageName = result.data?.getStringExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_PACKAGE) ?: return@registerForActivityResult
            viewModel.addCustomLock(name, packageName)
        }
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
                        showToast(message)
                    }
                }
                launch {
                    viewModel.customLocks.collect { locks ->
                        renderCustomLocks(locks)
                    }
                }
                launch {
                    viewModel.removedDefaults.collect { removed ->
                        renderDefaultLocks(removed)
                    }
                }
            }
        }
    }

    private fun setupHelpIcons() {
        binding.ivHelpBypass.setOnClickListener { showHelpDialog(getString(R.string.help_temp_bypass), getString(
            R.string.help_msg_temp_bypass)) }
        binding.ivHelpUninstall.setOnClickListener { showHelpDialog(getString(R.string.help_uninstall_lock), getString(
            R.string.help_msg_uninstall_lock)) }
        binding.ivHelpListLock.setOnClickListener { showHelpDialog(getString(R.string.help_list_lock), getString(
            R.string.help_msg_list_lock)) }
        binding.ivHelpSettingsLock.setOnClickListener { showHelpDialog(getString(R.string.help_settings_lock), getString(
            R.string.help_msg_settings_lock)) }
        binding.ivHelpTelegramChat.setOnClickListener { showHelpDialog(getString(R.string.help_telegram_chat), getString(
            R.string.help_msg_telegram_chat)) }
        binding.ivHelpPlatformSpecific.setOnClickListener { showHelpDialog(getString(R.string.help_platform_specific), getString(
            R.string.help_msg_platform_specific)) }
    }

    private fun setupListeners() {
        binding.btnPauseDetection.setOnClickListener {
            val duration = PAUSE_DETECTION_SECONDS.seconds.inWholeMilliseconds
            viewModel.triggerPauseDetection(duration)
            runPauseTimerUI(duration)
        }

        binding.btnUninstallLock.setOnClickListener {
            val isAdmin = devicePolicyManager.isAdminActive(componentName)
            if (isAdmin) {
                if (viewModel.checkAndBlockIfListLocked()) {

                    // TODO(samsung-olaf): temporary Samsung workaround
                    viewModel.setUninstallLockEnabled(false)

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

        binding.btnTelegramBlocker.setOnClickListener { viewModel.toggleTelegramBlocker() }

        binding.btnAddCustomPlatformLock.setOnClickListener {
            addCustomLockLauncher.launch(
                Intent(
                    requireContext(),
                    AddCustomLockActivity::class.java
                )
            )
        }

        setupLockLauncher(binding.btnTempLock, Constants.Keys.LIST_LOCK_END, Constants.Intents.LOCK_TYPE_LIST, R.string.toast_timer_running)
        setupLockLauncher(binding.btnSettingsLock, Constants.Keys.SETTINGS_LOCK_END, Constants.Intents.LOCK_TYPE_SETTINGS, R.string.toast_settings_lock_active)
        setupLockLauncher(binding.btnTempTelegramLock, Constants.Keys.TEMP_TELEGRAM_LOCK_END, Constants.Intents.LOCK_TYPE_TELEGRAM, R.string.toast_telegram_locked)
        setupLockLauncher(binding.btnTempRedditLock, Constants.Keys.TEMP_REDDIT_LOCK_END, Constants.Intents.LOCK_TYPE_REDDIT, R.string.toast_reddit_locked)
        setupLockLauncher(binding.btnTempTwitterLock, Constants.Keys.TEMP_TWITTER_LOCK_END, Constants.Intents.LOCK_TYPE_TWITTER, R.string.toast_twitter_locked)
        setupDefaultLockRemoval()
    }

    private fun setupLockLauncher(button: MaterialButton, prefKey: String, lockType: String, @StringRes toastMsg: Int) {
        button.setOnClickListener {
            if (activeTimers.containsKey(prefKey)) {
                Toast.makeText(requireContext(), getString(toastMsg), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(requireContext(), LockActivity::class.java).apply { putExtra(
                Constants.Intents.EXTRA_LOCK_TYPE, lockType) })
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
            binding.btnPauseDetection.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
            binding.btnPauseDetection.text = getString(R.string.btn_pause_detection, PAUSE_DETECTION_SECONDS)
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
                config.button.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
                config.button.alpha = 1.0f
            }
        }
        updateDefaultLockIcons()
    }

    private fun renderCustomLocks(locks: List<CustomLock>) {
        val currentTime = System.currentTimeMillis()


        activeTimers.keys.filter { key ->
            key.startsWith(Constants.Keys.CUSTOM_LOCK_PREF_PREFIX) && locks.none { it.prefKey == key }
        }.forEach { key ->
            activeTimers[key]?.cancel()
            activeTimers.remove(key)
        }

        binding.containerCustomPlatformLocks.removeAllViews()

        locks.forEach { lock ->

            val divider = View(requireContext())
            val dp1 = (resources.displayMetrics.density).toInt()
            val dp12 = (12 * resources.displayMetrics.density).toInt()
            divider.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp1).apply {
                setMargins(0, dp12, 0, dp12)
            }
            divider.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.containerCustomPlatformLocks.addView(divider)


            val rowBinding = ItemCustomLockRowBinding.inflate(layoutInflater, binding.containerCustomPlatformLocks, false)
            val endTime = viewModel.getLockEndTime(lock.prefKey)
            val isTimerActive = endTime > currentTime

            val config = LockTimerConfig(
                prefKey = lock.prefKey,
                button = rowBinding.btnCustomLockTimer,
                statusTextView = rowBinding.tvCustomLockStatus,
                statusStringResId = 0,
                customStatusLabel = lock.name,
                onTimerCleared = {
                    rowBinding.ivDeleteCustomLock.alpha = 1.0f
                }
            )

            if (isTimerActive) {
                activeTimers[lock.prefKey]?.cancel()
                activeTimers.remove(lock.prefKey)
                startLockTimer(endTime - currentTime, config)
                rowBinding.ivDeleteCustomLock.alpha = 0.3f
            }
            else {
                if (endTime > 0L) viewModel.clearLockTimer(lock.prefKey)
                rowBinding.tvCustomLockStatus.text = getString(
                    R.string.fmt_custom_lock_status, lock.name, getString(
                        R.string.status_off))
                rowBinding.tvCustomLockStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                rowBinding.btnCustomLockTimer.isEnabled = true
                rowBinding.btnCustomLockTimer.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
                rowBinding.btnCustomLockTimer.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
                rowBinding.btnCustomLockTimer.alpha = 1.0f
                rowBinding.ivDeleteCustomLock.alpha = 1.0f
            }

            rowBinding.btnCustomLockTimer.setOnClickListener {
                if (activeTimers.containsKey(lock.prefKey)) {
                    Toast.makeText(requireContext(), getString(R.string.toast_timer_running), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                startActivity(Intent(requireContext(), LockActivity::class.java).apply {
                    putExtra(Constants.Intents.EXTRA_LOCK_TYPE, Constants.Intents.LOCK_TYPE_CUSTOM)
                    putExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_PREF_KEY, lock.prefKey)
                    putExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_NAME, lock.name)
                })
            }

            rowBinding.ivDeleteCustomLock.setOnClickListener {
                if (activeTimers.containsKey(lock.prefKey)) {
                    Toast.makeText(requireContext(), getString(R.string.toast_cannot_remove_timer_active), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getString(R.string.dialog_title_remove_custom_lock))
                    .setMessage(getString(R.string.dialog_msg_remove_custom_lock, lock.name))
                    .setPositiveButton(getString(R.string.remove)) { _, _ -> viewModel.removeCustomLock(lock) }
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show()
            }

            binding.containerCustomPlatformLocks.addView(rowBinding.root)
        }
    }

    private fun setupDefaultLockRemoval() {
        defaultLocks.forEach { lock ->
            lock.deleteIcon.setOnClickListener {
                if (activeTimers.containsKey(lock.prefKey)) {
                    Toast.makeText(requireContext(), getString(R.string.toast_cannot_remove_timer_active), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val name = getString(lock.nameRes)
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getString(R.string.dialog_title_remove_custom_lock))
                    .setMessage(getString(R.string.dialog_msg_remove_custom_lock, name))
                    .setPositiveButton(getString(R.string.remove)) { _, _ -> viewModel.removeDefaultLock(lock.prefKey, name) }
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show()
            }
        }
    }

    private fun renderDefaultLocks(removed: Set<String>) {
        defaultLocks.forEach { lock ->
            val visibility = if (lock.prefKey in removed) View.GONE else View.VISIBLE
            lock.divider.visibility = visibility
            lock.row.visibility = visibility
        }
        updateDefaultLockIcons()
    }

    private fun updateDefaultLockIcons() {
        defaultLocks.forEach { lock ->
            lock.deleteIcon.alpha = if (activeTimers.containsKey(lock.prefKey)) 0.3f else 1.0f
        }
    }

    private fun startLockTimer(durationInMillis: Long, config: LockTimerConfig) {
        config.button.isEnabled = false
        config.button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
        config.button.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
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

                config.statusTextView.text = when {
                    config.customStatusLabel != null -> getString(R.string.fmt_custom_lock_status, config.customStatusLabel, formattedTime)
                    config.statusStringResId != 0 -> getString(config.statusStringResId, formattedTime)
                    else -> formattedTime
                }
            }

            override fun onFinish() {
                config.button.isEnabled = true
                config.button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
                config.button.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
                config.button.alpha = 1.0f

                val statusOff = getString(R.string.status_off)
                config.statusTextView.text = when {
                    config.customStatusLabel != null -> getString(R.string.fmt_custom_lock_status, config.customStatusLabel, statusOff)
                    config.statusStringResId != 0 -> getString(config.statusStringResId, statusOff)
                    else -> statusOff
                }
                config.statusTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))

                viewModel.clearLockTimer(config.prefKey)
                activeTimers.remove(config.prefKey)
                config.onTimerCleared?.invoke()
                updateDefaultLockIcons()
            }
        }.start()

        activeTimers[config.prefKey] = timer
    }

    private fun runPauseTimerUI(durationInMillis: Long) {
        binding.btnPauseDetection.isEnabled = false
        binding.btnPauseDetection.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
        binding.btnPauseDetection.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))

        pauseTimer?.cancel()
        pauseTimer = object : CountDownTimer(durationInMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                binding.btnPauseDetection.text = getString(R.string.btn_pause_detection_counting, millisUntilFinished / 1000)
            }
            override fun onFinish() {
                binding.btnPauseDetection.isEnabled = true
                binding.btnPauseDetection.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.error_red))
                binding.btnPauseDetection.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
                binding.btnPauseDetection.text = getString(R.string.btn_pause_detection, PAUSE_DETECTION_SECONDS)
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
            button.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            button.alpha = if (listLockActive) 0.5f else 1.0f
        }
        else {
            textView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            button.text = getString(R.string.enable)
            button.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            button.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
            button.alpha = 1.0f
        }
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