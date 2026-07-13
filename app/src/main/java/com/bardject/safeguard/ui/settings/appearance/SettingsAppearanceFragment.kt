package com.bardject.safeguard.ui.settings.appearance

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.ui.settings.AppLanguage
import com.bardject.safeguard.R
import com.bardject.safeguard.ui.settings.ThemeMode
import com.bardject.safeguard.databinding.FragmentSettingsAppearanceBinding
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class SettingsAppearanceFragment : Fragment() {
    private var _binding: FragmentSettingsAppearanceBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsAppearanceViewModel by viewModels()
    private val themeModes = ThemeMode.entries
    private val appLanguages = AppLanguage.entries

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsAppearanceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupThemeDropdown()
        setupLanguageDropdown()
        setupListeners()
        observeViewModel()
    }

    private fun setupThemeDropdown() {
        binding.activeThemeMode.setSimpleItems(R.array.theme_mode_options)

        binding.activeThemeMode.setOnItemClickListener { _, _, position, _ ->
            val mode = themeModes[position]

            binding.activeThemeMode.dismissDropDown()
            binding.activeThemeMode.clearFocus()

            viewLifecycleOwner.lifecycleScope.launch {
                delay(200.milliseconds)
                viewModel.setThemeMode(mode)
            }
        }
    }

    private fun setupLanguageDropdown() {
        binding.activeAppLanguage.setSimpleItems(R.array.language_options)

        binding.activeAppLanguage.setOnItemClickListener { _, _, position, _ ->
            val language = appLanguages[position]

            binding.activeAppLanguage.dismissDropDown()
            binding.activeAppLanguage.clearFocus()

            viewLifecycleOwner.lifecycleScope.launch {
                delay(200.milliseconds)
                viewModel.setAppLanguage(language)
            }
        }
    }

    private fun setupListeners() {
        binding.ivBack.setOnRippleClickListener {
            findNavController().popBackStack()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.themeMode.collect { mode ->
                        val label = resources.getStringArray(R.array.theme_mode_options)[mode.ordinal]

                        if (binding.activeThemeMode.text.toString() != label) {
                            binding.activeThemeMode.setText(label, false)
                        }
                    }
                }
                launch {
                    viewModel.appLanguage.collect { language ->
                        val label = resources.getStringArray(R.array.language_options)[language.ordinal]

                        if (binding.activeAppLanguage.text.toString() != label) {
                            binding.activeAppLanguage.setText(label, false)
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}