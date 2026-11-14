package com.bardject.safeguard.ui.settings.applock

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.NumberPicker
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.DialogAutoRemoveBinding
import com.bardject.safeguard.databinding.DialogLockDelayBinding
import com.bardject.safeguard.databinding.FragmentSettingsAppLockBinding
import com.bardject.safeguard.ui.applock.AppLockActivity
import com.bardject.safeguard.ui.applock.AppLockType
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.bardject.safeguard.ui.common.showBiometricPrompt
import com.bardject.safeguard.ui.common.showToast
import com.bardject.safeguard.ui.common.updateScreenshotBlock
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.hours

class SettingsAppLockFragment : Fragment() {
    private var _binding: FragmentSettingsAppLockBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsAppLockViewModel by viewModels()
    private val lockTypes = AppLockType.entries
    private val lockTypeButtons get() = listOf(binding.rbLockNone, binding.rbLockPin, binding.rbLockPassword, binding.rbLockPattern)
    private val verifyLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.refresh()
            when {
                viewModel.pendingRegenerate -> viewModel.regenerateRecoveryKeys()
                viewModel.pendingAutoRemove -> showAutoRemoveDialog()
                else -> applyPendingLockType()
            }
        }
        else
            viewModel.pendingLockType = null
        viewModel.pendingRegenerate = false
        viewModel.pendingAutoRemove = false
        viewModel.refresh()
        renderLockType(viewModel.lockType.value)
    }
    private val setupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
        renderLockType(viewModel.lockType.value)
    }
    private val saveKeysLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(Constants.System.MIME_TYPE_TEXT)
    ) { uri: Uri? ->
        uri?.let { viewModel.saveRecoveryKeys(it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsAppLockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupLockTypeList()
        setupListeners()
        observeViewModel()
    }

    private fun setupLockTypeList() {
        val labels = resources.getStringArray(R.array.app_lock_type_options)

        lockTypeButtons.forEachIndexed { index, button ->
            button.text = labels[index]
            button.setOnClickListener {
                if (lockTypes[index] != viewModel.lockType.value)
                    requestLockType(lockTypes[index])
            }
        }
    }

    private fun setupListeners() {
        binding.ivBack.setOnRippleClickListener {
            findNavController().popBackStack()
        }

        binding.btnChangeAppLock.setOnClickListener {
            requestLockType(viewModel.lockType.value)
        }

        binding.btnBiometricToggle.setOnClickListener {
            if (viewModel.isBiometricEnabled.value)
                viewModel.setBiometricEnabled(false)
            else if (viewModel.canEnableBiometric())
                requireActivity().showBiometricPrompt { viewModel.setBiometricEnabled(true) }
        }

        binding.btnScreenshotToggle.setOnClickListener {
            viewModel.setScreenshotBlockEnabled(!viewModel.isScreenshotBlockEnabled.value)
            requireActivity().updateScreenshotBlock()
        }

        binding.btnAutoUnlockToggle.setOnClickListener {
            viewModel.setAutoUnlockEnabled(!viewModel.isAutoUnlockEnabled.value)
        }

        binding.curtainRecoveryKeys.setOnClickListener {
            binding.curtainRecoveryKeys.reveal()
        }

        binding.tvRecoveryKeys.setOnClickListener {
            if (viewModel.recoveryKeys.value.isNotEmpty())
                binding.curtainRecoveryKeys.cover()
        }

        binding.btnCopyKeys.setOnClickListener { copyRecoveryKeys() }

        binding.btnSaveKeys.setOnClickListener { saveKeysLauncher.launch(Constants.System.RECOVERY_KEYS_FILE_NAME) }

        binding.btnNewKeys.setOnClickListener {
            viewModel.pendingRegenerate = true
            verifyLauncher.launch(buildLockIntent(Constants.Intents.APP_LOCK_MODE_VERIFY))
        }

        binding.btnAutoRemoveToggle.setOnClickListener {
            if (viewModel.autoRemoveEnd.value > 0L) {
                viewModel.stopAutoRemove()
            }
            else {
                viewModel.pendingAutoRemove = true
                verifyLauncher.launch(buildLockIntent(Constants.Intents.APP_LOCK_MODE_VERIFY))
            }
        }

        binding.btnLockDelayChange.setOnClickListener { showLockDelayDialog() }
    }

    private fun requestLockType(type: AppLockType) {
        val current = viewModel.lockType.value
        viewModel.pendingLockType = type
        if (current == AppLockType.NONE)
            applyPendingLockType()
        else
            verifyLauncher.launch(buildLockIntent(Constants.Intents.APP_LOCK_MODE_VERIFY))
    }

    private fun applyPendingLockType() {
        val type = viewModel.pendingLockType ?: return
        viewModel.pendingLockType = null

        if (type == AppLockType.NONE) {
            viewModel.disableLock()
        }
        else {
            val intent = buildLockIntent(Constants.Intents.APP_LOCK_MODE_SETUP)
            intent.putExtra(Constants.Intents.EXTRA_APP_LOCK_TYPE, type.ordinal)
            setupLauncher.launch(intent)
        }
    }

    private fun buildLockIntent(mode: String): Intent {
        return Intent(requireContext(), AppLockActivity::class.java)
            .putExtra(Constants.Intents.EXTRA_APP_LOCK_MODE, mode)
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.lockType.collect { type ->
                        renderLockType(type)
                        renderBiometric()
                        renderAutoUnlock()
                        renderRecoveryKeys()
                        renderAutoRemove()
                        renderLockDelay()
                    }
                }
                launch {
                    viewModel.isBiometricEnabled.collect {
                        renderBiometric()
                    }
                }
                launch {
                    viewModel.isAutoUnlockEnabled.collect {
                        renderAutoUnlock()
                    }
                }
                launch {
                    viewModel.isScreenshotBlockEnabled.collect { isEnabled ->
                        renderScreenshotBlock(isEnabled)
                    }
                }
                launch {
                    viewModel.uiEvent.collect { message ->
                        showToast(message)
                    }
                }
                launch {
                    viewModel.recoveryKeys.collect {
                        renderRecoveryKeys()
                    }
                }
                launch {
                    viewModel.autoRemoveEnd.collect {
                        renderAutoRemove()
                    }
                }
                launch {
                    viewModel.lockDelayMinutes.collect {
                        renderLockDelay()
                    }
                }
            }
        }
    }

    private fun renderLockType(type: AppLockType) {
        val label = resources.getStringArray(R.array.app_lock_type_options)[type.ordinal]

        lockTypeButtons[type.ordinal].isChecked = true

        binding.btnChangeAppLock.text = getString(R.string.btn_change_app_lock, label)
        binding.btnChangeAppLock.visibility = if (type == AppLockType.NONE) View.GONE else View.VISIBLE
    }

    private fun renderBiometric() {
        val isEnabled = viewModel.isBiometricEnabled.value
        val hasLock = viewModel.lockType.value != AppLockType.NONE
        val canToggle = isEnabled || hasLock
        val statusText = getString(if (isEnabled) R.string.status_on else R.string.status_off)
        binding.tvBiometricStatus.text = getString(R.string.biometric_status, statusText)

        if (isEnabled) {
            binding.tvBiometricStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnBiometricToggle.text = getString(R.string.disable)
            binding.btnBiometricToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnBiometricToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
        }
        else {
            binding.tvBiometricStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnBiometricToggle.text = getString(R.string.enable)
            binding.btnBiometricToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), if (hasLock) R.color.royal_purple else R.color.surface_light))
            binding.btnBiometricToggle.setTextColor(ContextCompat.getColor(requireContext(), if (hasLock) R.color.text_on_accent else R.color.text_primary))
        }
        binding.btnBiometricToggle.isEnabled = canToggle
        binding.btnBiometricToggle.alpha = if (canToggle) 1.0f else 0.5f
    }

    private fun renderAutoUnlock() {
        val isEnabled = viewModel.isAutoUnlockEnabled.value
        val type = viewModel.lockType.value
        val canToggle = isEnabled || type == AppLockType.PIN || type == AppLockType.PASSWORD
        val statusText = getString(if (isEnabled) R.string.status_on else R.string.status_off)
        binding.tvAutoUnlockStatus.text = getString(R.string.auto_unlock_status, statusText)

        if (isEnabled) {
            binding.tvAutoUnlockStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnAutoUnlockToggle.text = getString(R.string.disable)
            binding.btnAutoUnlockToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnAutoUnlockToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
        }
        else {
            binding.tvAutoUnlockStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnAutoUnlockToggle.text = getString(R.string.enable)
            binding.btnAutoUnlockToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), if (canToggle) R.color.royal_purple else R.color.surface_light))
            binding.btnAutoUnlockToggle.setTextColor(ContextCompat.getColor(requireContext(), if (canToggle) R.color.text_on_accent else R.color.text_primary))
        }
        binding.btnAutoUnlockToggle.isEnabled = canToggle
        binding.btnAutoUnlockToggle.alpha = if (canToggle) 1.0f else 0.5f
    }

    private fun renderScreenshotBlock(isEnabled: Boolean) {
        val statusText = getString(if (isEnabled) R.string.status_on else R.string.status_off)
        binding.tvScreenshotStatus.text = getString(R.string.screenshot_block_status, statusText)

        if (isEnabled) {
            binding.tvScreenshotStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnScreenshotToggle.text = getString(R.string.disable)
            binding.btnScreenshotToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnScreenshotToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
        }
        else {
            binding.tvScreenshotStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnScreenshotToggle.text = getString(R.string.enable)
            binding.btnScreenshotToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            binding.btnScreenshotToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
        }
    }

    private fun renderRecoveryKeys() {
        val keys = viewModel.recoveryKeys.value
        binding.cardRecoveryKeys.visibility = if (viewModel.lockType.value == AppLockType.NONE) View.GONE else View.VISIBLE
        binding.tvRecoveryKeys.text = if (keys.isEmpty())
            getString(R.string.recovery_keys_empty)
        else
            keys.mapIndexed { index, key -> "${index + 1}. $key" }.joinToString("\n")
        binding.rowRecoveryActions.visibility = if (keys.isEmpty()) View.GONE else View.VISIBLE
        if (keys.isEmpty())
            binding.curtainRecoveryKeys.visibility = View.GONE
    }

    private fun copyRecoveryKeys() {
        val clip = ClipData.newPlainText("recovery_keys", viewModel.recoveryKeys.value.joinToString("\n"))
        clip.description.extras = PersistableBundle().apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        }
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        @Suppress("UsePropertyAccessSyntax")
        clipboard.setPrimaryClip(clip)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2)
            showToast(getString(R.string.toast_copied))
    }

    private fun renderAutoRemove() {
        val end = viewModel.autoRemoveEnd.value
        val isEnabled = end > 0L
        val canToggle = isEnabled || viewModel.lockType.value != AppLockType.NONE

        if (isEnabled) {
            val hourMillis = 1.hours.inWholeMilliseconds
            val totalHours = ((end - System.currentTimeMillis()).coerceAtLeast(0L) + hourMillis - 1) / hourMillis
            binding.tvAutoRemoveStatus.text = getString(R.string.auto_remove_status_on, totalHours / 24, totalHours % 24)
            binding.tvAutoRemoveStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnAutoRemoveToggle.text = getString(R.string.disable)
            binding.btnAutoRemoveToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnAutoRemoveToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
        }
        else {
            binding.tvAutoRemoveStatus.text = getString(R.string.auto_remove_status_off)
            binding.tvAutoRemoveStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnAutoRemoveToggle.text = getString(R.string.enable)
            binding.btnAutoRemoveToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), if (canToggle) R.color.royal_purple else R.color.surface_light))
            binding.btnAutoRemoveToggle.setTextColor(ContextCompat.getColor(requireContext(), if (canToggle) R.color.text_on_accent else R.color.text_primary))
        }
        binding.btnAutoRemoveToggle.isEnabled = canToggle
        binding.btnAutoRemoveToggle.alpha = if (canToggle) 1.0f else 0.5f
    }

    private fun showAutoRemoveDialog() {
        if (viewModel.lockType.value == AppLockType.NONE)
            return

        val dialogBinding = DialogAutoRemoveBinding.inflate(layoutInflater)
        dialogBinding.npRemoveDays.apply { minValue = 0; maxValue = 30; value = 1 }
        dialogBinding.npRemoveHours.apply { minValue = 0; maxValue = 23; value = 0 }

        val updatePreview = {
            dialogBinding.tvRemovePreview.text = getString(
                R.string.fmt_auto_remove_duration, dialogBinding.npRemoveDays.value, dialogBinding.npRemoveHours.value
            )
        }
        val listener = NumberPicker.OnValueChangeListener { _, _, _ -> updatePreview() }
        dialogBinding.npRemoveDays.setOnValueChangedListener(listener)
        dialogBinding.npRemoveHours.setOnValueChangedListener(listener)
        updatePreview()

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.dialog_title_auto_remove))
            .setMessage(getString(R.string.dialog_msg_auto_remove))
            .setView(dialogBinding.root)
            .setPositiveButton(getString(R.string.btn_start_timer), null)
            .setNegativeButton(getString(R.string.cancel), null)
            .show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val totalHours = dialogBinding.npRemoveDays.value * 24 + dialogBinding.npRemoveHours.value
            if (totalHours < 1) {
                showToast(getString(R.string.toast_auto_remove_min))
            }
            else {
                viewModel.startAutoRemove(totalHours.hours.inWholeMilliseconds)
                dialog.dismiss()
            }
        }
    }

    private fun renderLockDelay() {
        val canChange = viewModel.lockType.value != AppLockType.NONE
        binding.tvLockDelayStatus.text = getString(R.string.lock_delay_status, formatLockDelay(viewModel.lockDelayMinutes.value))
        binding.btnLockDelayChange.setBackgroundColor(ContextCompat.getColor(requireContext(), if (canChange) R.color.royal_purple else R.color.surface_light))
        binding.btnLockDelayChange.setTextColor(ContextCompat.getColor(requireContext(), if (canChange) R.color.text_on_accent else R.color.text_primary))
        binding.btnLockDelayChange.isEnabled = canChange
        binding.btnLockDelayChange.alpha = if (canChange) 1.0f else 0.5f
    }

    private fun formatLockDelay(minutes: Int): String =
        if (minutes == 0)
            getString(R.string.lock_delay_immediately)
        else
            getString(R.string.fmt_lock_delay, minutes / 60, minutes % 60)

    private fun showLockDelayDialog() {
        val current = viewModel.lockDelayMinutes.value
        val dialogBinding = DialogLockDelayBinding.inflate(layoutInflater)
        dialogBinding.npDelayHours.apply { minValue = 0; maxValue = 23; value = current / 60 }
        dialogBinding.npDelayMinutes.apply { minValue = 0; maxValue = 59; value = current % 60 }

        val updatePreview = {
            val minutes = dialogBinding.npDelayHours.value * 60 + dialogBinding.npDelayMinutes.value
            dialogBinding.tvDelayPreview.text = getString(R.string.lock_delay_status, formatLockDelay(minutes))
        }
        val listener = NumberPicker.OnValueChangeListener { _, _, _ -> updatePreview() }
        dialogBinding.npDelayHours.setOnValueChangedListener(listener)
        dialogBinding.npDelayMinutes.setOnValueChangedListener(listener)
        updatePreview()

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.dialog_title_lock_delay))
            .setMessage(getString(R.string.dialog_msg_lock_delay))
            .setView(dialogBinding.root)
            .setPositiveButton(getString(R.string.btn_save_delay)) { _, _ ->
                viewModel.setLockDelayMinutes(dialogBinding.npDelayHours.value * 60 + dialogBinding.npDelayMinutes.value)
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    override fun onStart() {
        super.onStart()
        viewModel.refresh()
    }

    override fun onStop() {
        super.onStop()
        if (viewModel.recoveryKeys.value.isNotEmpty())
            _binding?.curtainRecoveryKeys?.cover(animated = false)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}