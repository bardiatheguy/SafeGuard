package com.bardject.safeguard.ui.settings.defaults

import android.annotation.SuppressLint
import android.graphics.Rect
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.NumberPicker
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentSettingsBlockingDefaultsBinding
import com.bardject.safeguard.ui.common.hideKeyboard
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.bardject.safeguard.ui.common.showToast
import kotlinx.coroutines.launch

class SettingsBlockingDefaultsFragment : Fragment() {
    private var _binding: FragmentSettingsBlockingDefaultsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsBlockingDefaultsViewModel by viewModels()
    private var isKeyboardShowing = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBlockingDefaultsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupPickers()
        setupListeners()
        setupKeyboardScroll()
        observeViewModel()
        setupBypassPicker()
        setupSafeUrl()
    }

    private fun setupPickers() {
        binding.npDefaultDays.apply { minValue = 0; maxValue = 30; value = viewModel.defaultDays }
        binding.npDefaultHours.apply { minValue = 0; maxValue = 23; value = viewModel.defaultHours }
        binding.npDefaultMinutes.apply { minValue = 0; maxValue = 59; value = viewModel.defaultMinutes }

        val listener = NumberPicker.OnValueChangeListener { _, _, _ ->
            updatePreviewText()
            updateTimerSaveButtonState()
        }
        binding.npDefaultDays.setOnValueChangedListener(listener)
        binding.npDefaultHours.setOnValueChangedListener(listener)
        binding.npDefaultMinutes.setOnValueChangedListener(listener)
        updatePreviewText()
        updateTimerSaveButtonState()

        binding.etBlockMessage.setText(viewModel.customBlockMessage)

        binding.etBlockMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateMessageSaveButtonState()
            }
        })
        updateMessageSaveButtonState()
    }

    private fun updatePreviewText() {
        val d = binding.npDefaultDays.value
        val h = binding.npDefaultHours.value
        val m = binding.npDefaultMinutes.value
        binding.tvDefaultPreview.text = getString(R.string.fmt_lock_duration, d, h, m)
    }

    private fun updateTimerSaveButtonState() {
        val hasChanges = binding.npDefaultDays.value != viewModel.defaultDays ||
                binding.npDefaultHours.value != viewModel.defaultHours ||
                binding.npDefaultMinutes.value != viewModel.defaultMinutes

        binding.btnSaveDefaultTimer.setBackgroundColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.royal_purple else R.color.surface_light
            )
        )
        binding.btnSaveDefaultTimer.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.text_on_accent else R.color.text_primary
            )
        )
    }

    private fun updateMessageSaveButtonState() {
        val currentMessage = binding.etBlockMessage.text.toString().trim()
        val hasChanges = currentMessage != viewModel.customBlockMessage

        binding.btnSaveBlockMessage.setBackgroundColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.royal_purple else R.color.surface_light
            )
        )
        binding.btnSaveBlockMessage.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.text_on_accent else R.color.text_primary
            )
        )
    }

    private fun setupBypassPicker() {
        binding.npBypassSeconds.apply {
            minValue = Constants.Defaults.BYPASS_SECONDS_MIN
            maxValue = Constants.Defaults.BYPASS_SECONDS_MAX
            value = viewModel.bypassSeconds
        }
        binding.npBypassSeconds.setOnValueChangedListener { _, _, _ -> updateBypassUi() }
        updateBypassUi()
    }

    private fun updateBypassUi() {
        val isLocked = viewModel.isListLockActive()
        val canSave = !isLocked && binding.npBypassSeconds.value != viewModel.bypassSeconds

        binding.npBypassSeconds.isEnabled = !isLocked
        binding.npBypassSeconds.alpha = if (isLocked) 0.5f else 1.0f
        binding.btnSaveBypass.alpha = if (isLocked) 0.5f else 1.0f
        binding.btnSaveBypass.setBackgroundColor(
            ContextCompat.getColor(requireContext(), if (canSave) R.color.royal_purple else R.color.surface_light)
        )
        binding.btnSaveBypass.setTextColor(
            ContextCompat.getColor(requireContext(), if (canSave) R.color.text_on_accent else R.color.text_primary)
        )
    }

    private fun setupSafeUrl() {
        binding.etSafeUrl.setText(viewModel.customSafeUrl)
        binding.etSafeUrl.doOnTextChanged { _, _, _, _ -> updateSafeUrlSaveButtonState() }
        updateSafeUrlSaveButtonState()
    }

    private fun updateSafeUrlSaveButtonState() {
        val hasChanges = binding.etSafeUrl.text.toString().trim() != viewModel.customSafeUrl

        binding.btnSaveSafeUrl.setBackgroundColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.royal_purple else R.color.surface_light
            )
        )
        binding.btnSaveSafeUrl.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (hasChanges) R.color.text_on_accent else R.color.text_primary
            )
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {
        binding.ivBack.setOnRippleClickListener {
            findNavController().popBackStack()
        }

        binding.btnSaveDefaultTimer.setOnClickListener {
            viewModel.setDefaultDuration(
                binding.npDefaultDays.value,
                binding.npDefaultHours.value,
                binding.npDefaultMinutes.value
            )
            updateTimerSaveButtonState()
            hideKeyboard()
        }

        binding.btnSaveBypass.setOnClickListener {
            viewModel.setBypassSeconds(binding.npBypassSeconds.value)
            updateBypassUi()
        }

        binding.btnSaveBlockMessage.setOnClickListener {
            viewModel.saveBlockMessage(binding.etBlockMessage.text.toString())
            updateMessageSaveButtonState()
            hideKeyboard()
        }

        binding.btnSaveSafeUrl.setOnClickListener {
            if (viewModel.saveSafeUrl(binding.etSafeUrl.text.toString()))
                binding.etSafeUrl.setText(viewModel.customSafeUrl)
            updateSafeUrlSaveButtonState()
            hideKeyboard()
        }

        binding.etSafeUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                binding.btnSaveSafeUrl.performClick()
                true
            }
            else
                false
        }

        binding.etBlockMessage.setOnTouchListener { v, _ ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
    }

    private fun setupKeyboardScroll() {
        val scrollView = binding.root
        val focusAction = { target: View ->
            scrollView.postDelayed({
                val rect = Rect()
                target.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(target, rect)
                scrollView.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etBlockMessage.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction(binding.btnSaveBlockMessage)
        }
        binding.etBlockMessage.setOnClickListener {
            focusAction(binding.btnSaveBlockMessage)
        }

        binding.etSafeUrl.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction(binding.btnSaveSafeUrl)
        }
        binding.etSafeUrl.setOnClickListener {
            focusAction(binding.btnSaveSafeUrl)
        }

        ViewCompat.setOnApplyWindowInsetsListener(scrollView) { _, insets ->
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                scrollView.post {
                    scrollView.smoothScrollTo(0, 0)
                }
                binding.etBlockMessage.clearFocus()
                binding.etSafeUrl.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiEvent.collect { message ->
                    showToast(message)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateBypassUi()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}