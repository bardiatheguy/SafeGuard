package com.bardject.safeguard.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentSettingsBinding
import com.bardject.safeguard.ui.common.setOnRippleClickListener

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rowSettingsAppearance.setOnRippleClickListener {
            findNavController().navigate(R.id.action_settings_to_appearance)
        }
        binding.rowSettingsData.setOnRippleClickListener {
            findNavController().navigate(R.id.action_settings_to_data)
        }
        binding.rowSettingsBlockingDefaults.setOnRippleClickListener {
            findNavController().navigate(R.id.action_settings_to_blocking_defaults)
        }
        binding.rowSettingsAppLock.setOnRippleClickListener {
            findNavController().navigate(R.id.action_settings_to_app_lock)
        }
        binding.rowSettingsAbout.setOnRippleClickListener {
            findNavController().navigate(R.id.action_settings_to_about)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}