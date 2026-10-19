package com.bardject.safeguard.ui.settings.applock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentSettingsAppLockBinding
import com.bardject.safeguard.ui.applock.AppLockActivity
import com.bardject.safeguard.ui.applock.AppLockType
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.bardject.safeguard.ui.common.showBiometricPrompt
import com.bardject.safeguard.ui.common.showToast
import com.bardject.safeguard.ui.common.updateScreenshotBlock
import kotlinx.coroutines.launch

class SettingsAppLockFragment : Fragment() {
    private var _binding: FragmentSettingsAppLockBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsAppLockViewModel by viewModels()
    private val lockTypes = AppLockType.entries
    private val lockTypeButtons get() = listOf(binding.rbLockNone, binding.rbLockPin, binding.rbLockPassword, binding.rbLockPattern)

    private val verifyLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK)
            applyPendingLockType()
        else
            viewModel.pendingLockType = null
        renderLockType(viewModel.lockType.value)
    }

    private val setupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
        renderLockType(viewModel.lockType.value)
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
}