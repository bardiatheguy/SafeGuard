package com.bardject.safeguard.ui.settings.about

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.BuildConfig
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentSettingsAboutBinding
import com.bardject.safeguard.databinding.ItemAboutLinkBinding
import com.bardject.safeguard.databinding.ItemWalletBinding
import com.bardject.safeguard.ui.common.copyToClipboard
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.bardject.safeguard.ui.common.showToast

class SettingsAboutFragment : Fragment() {
    private var _binding: FragmentSettingsAboutBinding? = null
    private val binding get() = _binding!!

    private data class AboutLink(
        @param:StringRes val titleRes: Int,
        @param:StringRes val descRes: Int,
        @param:DrawableRes val iconRes: Int = R.drawable.ic_chevron_right,
        val onClick: () -> Unit
    )

    private val links = listOf(
        AboutLink(R.string.about_source, R.string.about_source_desc) { openLink(Constants.Links.GITHUB) },
        AboutLink(R.string.about_issues, R.string.about_issues_desc) { openLink(Constants.Links.ISSUES) },
        AboutLink(R.string.about_device_info, R.string.about_device_info_desc, R.drawable.ic_copy) { copyDeviceInfo() },
        AboutLink(R.string.about_updates, R.string.about_updates_desc) { openLink(Constants.Links.RELEASES) },
        AboutLink(R.string.about_translate, R.string.about_translate_desc) { openLink(Constants.Links.ISSUES) },
        AboutLink(R.string.about_license, R.string.about_license_desc) { openLink(Constants.Links.LICENSE) }
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsAboutBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvAboutVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        binding.ivBack.setOnRippleClickListener {
            findNavController().popBackStack()
        }

        setupLinks()
        setupWallets()
    }

    private fun setupLinks() {
        for ((titleRes, descRes, iconRes, onClick) in links) {
            val row = ItemAboutLinkBinding.inflate(layoutInflater, binding.llAboutLinks, false)
            row.tvAboutLinkTitle.setText(titleRes)
            row.tvAboutLinkDesc.setText(descRes)
            row.ivAboutLinkIcon.setImageResource(iconRes)
            row.root.setOnRippleClickListener { onClick() }
            binding.llAboutLinks.addView(row.root)
        }
    }

    private fun setupWallets() {
        for ((label, address) in Wallet.ALL) {
            val row = ItemWalletBinding.inflate(layoutInflater, binding.llWallets, false)
            row.tvWalletLabel.text = label
            row.tvWalletAddress.text = address
            row.root.setOnClickListener { requireContext().copyToClipboard(address) }
            binding.llWallets.addView(row.root)
        }
    }

    private fun openLink(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { showToast(getString(R.string.toast_browser_error)) }
    }

    private fun copyDeviceInfo() {
        val info = getString(
            R.string.fmt_device_info,
            BuildConfig.VERSION_NAME,
            Build.VERSION.RELEASE,
            Build.VERSION.SDK_INT,
            Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            Build.MODEL
        )
        requireContext().copyToClipboard(info)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}