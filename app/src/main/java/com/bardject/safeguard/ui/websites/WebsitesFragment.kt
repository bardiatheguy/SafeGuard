package com.bardject.safeguard.ui.websites

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.GuardScreenManager
import com.bardject.safeguard.databinding.FragmentWebsitesBinding
import com.bardject.safeguard.service.MyAccessibilityService
import com.bardject.safeguard.ui.common.BlocklistAdapter
import com.bardject.safeguard.ui.common.hideKeyboard
import com.bardject.safeguard.ui.common.showHelpDialog
import com.bardject.safeguard.ui.common.showToast
import kotlinx.coroutines.launch

class WebsitesFragment : Fragment() {

    private var _binding: FragmentWebsitesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: WebsitesViewModel by viewModels()
    private lateinit var blockedSitesAdapter: BlocklistAdapter
    private var isKeyboardShowing = false

    private val importLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { viewModel.importSitesFromUri(it) }
    }
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(
            Constants.System.MIME_TYPE_TEXT)) { uri: Uri? ->
        uri?.let { viewModel.exportSitesToUri(it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentWebsitesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        setupSearchFocusBehavior()
        setupKeyboardScroll()

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, 0, 0, imeInsets.bottom)

            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                binding.nsvHeaderContainer.post {
                    binding.nsvHeaderContainer.smoothScrollTo(0, 0)
                }
                binding.etUrl.clearFocus()
                binding.etSearch.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }

        updateUsageStatus()
        updateAccessibilityStatus()
        updateBatteryStatus()
        updateOverlayStatus()

        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        updateUsageStatus()
        updateAccessibilityStatus()
        updateBatteryStatus()
        updateOverlayStatus()

        viewModel.loadSites()
    }

    private fun setupRecyclerView() {
        blockedSitesAdapter = BlocklistAdapter(isRemovalAllowed = true) { site, _ ->
            viewModel.removeSite(site)
        }
        binding.lvBlockedSites.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = blockedSitesAdapter
        }
    }

    @SuppressLint("BatteryLife")
    private fun setupListeners() {
        binding.cardUsageWarning.setOnClickListener {
            viewModel.armScreenRecording(Constants.Keys.GUARD_SCREEN_USAGE)
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        binding.cardAccessibilityWarning.setOnClickListener {
            viewModel.armScreenRecording(Constants.Keys.GUARD_SCREEN_ACCESSIBILITY)
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.cardBatteryWarning.setOnClickListener {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:${requireContext().packageName}".toUri()
            }
            startActivity(intent)
        }

        binding.cardOverlayWarning.setOnClickListener {
            viewModel.armScreenRecording(Constants.Keys.GUARD_SCREEN_OVERLAY)
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = "package:${requireContext().packageName}".toUri()
            }
            startActivity(intent)
        }

        binding.ivHelpUsage.setOnClickListener { showHelpDialog(getString(R.string.usage_warning_title), getString(R.string.help_msg_usage)) }
        binding.ivHelpAccessibility.setOnClickListener { showHelpDialog(getString(R.string.accessibility_warning_title), getString(
            R.string.help_msg_accessibility)) }
        binding.ivHelpBattery.setOnClickListener { showHelpDialog(getString(R.string.battery_warning_title), getString(
            R.string.help_msg_battery)) }
        binding.ivHelpOverlay.setOnClickListener { showHelpDialog(getString(R.string.overlay_warning_title), getString(
            R.string.help_msg_overlay)) }
        binding.ivHelpAddSite.setOnClickListener { showHelpDialog(getString(R.string.add_protected_site_title), getText(
            R.string.help_msg_add_site)) }

        binding.btnAdd.setOnClickListener {
            val input = binding.etUrl.text.toString().trim()
            if (input.isNotEmpty()) {
                viewModel.addSite(input)
                binding.etUrl.text.clear()
                hideKeyboard()
            }
            else {
                Toast.makeText(requireContext(), getString(R.string.toast_enter_website), Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnLoad.setOnClickListener { importLauncher.launch(Constants.System.MIME_TYPE_TEXT) }
        binding.btnExport.setOnClickListener { exportLauncher.launch(Constants.System.BACKUP_FILE_NAME) }

        binding.etUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                binding.btnAdd.performClick()
                true
            }
            else
                false
        }
    }

    private fun setupSearchFocusBehavior() {
        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            if (event != null && event.action == KeyEvent.ACTION_UP) {
                return@setOnEditorActionListener false
            }

            val isEnterPressed = actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_UNSPECIFIED ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)

            if (isEnterPressed) {
                hideKeyboard()
                binding.etSearch.clearFocus()
                true
            }
            else {
                false
            }
        }

        binding.etSearch.doOnTextChanged { text, _, _, _ ->
            viewModel.updateSearchQuery(text?.toString().orEmpty())
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.displayedSites.collect { result ->
                        blockedSitesAdapter.submitList(null) {
                            blockedSitesAdapter.submitList(result.sites) {
                                blockedSitesAdapter.notifyDataSetChanged()
                                binding.lvBlockedSites.post {
                                    binding.lvBlockedSites.invalidate()
                                    binding.lvBlockedSites.requestLayout()
                                }
                            }
                        }
                        updateSearchResults(result)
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

    private fun updateSearchResults(result: SiteList) {
        val shown = result.sites.size
        binding.tvTargetsTitle.text = if (shown == result.total)
            getString(R.string.targets_title_total, result.total)
        else
            getString(R.string.targets_title_filtered, shown, result.total)

        val noMatches = shown == 0 && result.total > 0
        binding.tvNoMatches.visibility = if (noMatches) View.VISIBLE else View.GONE
        binding.lvBlockedSites.visibility = if (noMatches) View.GONE else View.VISIBLE
    }

    private fun updateUsageStatus() {
        val hasAccess = GuardScreenManager.hasUsageAccess(requireContext())
        binding.cardUsageWarning.visibility = if (hasAccess) View.GONE else View.VISIBLE
    }

    private fun updateAccessibilityStatus() {
        val isEnabled = isAccessibilityServiceEnabled()
        binding.tvSystemStatusText.visibility = if (isEnabled) View.VISIBLE else View.GONE
        binding.tvStatusBadge.visibility = if (isEnabled) View.GONE else View.VISIBLE
        binding.cardAccessibilityWarning.visibility = if (isEnabled) View.GONE else View.VISIBLE
    }

    private fun updateBatteryStatus() {
        val pm = requireContext().getSystemService(Context.POWER_SERVICE) as PowerManager
        val isIgnoring = pm.isIgnoringBatteryOptimizations(requireContext().packageName)
        binding.cardBatteryWarning.visibility = if (isIgnoring) View.GONE else View.VISIBLE
    }

    private fun updateOverlayStatus() {
        val needsOverlay = isAccessibilityServiceEnabled() && !Settings.canDrawOverlays(requireContext())
        binding.cardOverlayWarning.visibility = if (needsOverlay) View.VISIBLE else View.GONE
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val service = "${requireContext().packageName}/${MyAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(requireContext().contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabledServices?.contains(service, ignoreCase = true) == true
    }

    private fun setupKeyboardScroll() {
        val scrollView = binding.nsvHeaderContainer

        val focusOnAdd = {
            scrollView.postDelayed({
                val rect = Rect()
                binding.btnAdd.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(binding.btnAdd, rect)
                scrollView.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        val focusOnSearch = {
            scrollView.postDelayed({
                val rect = Rect()
                binding.etSearch.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(binding.etSearch, rect)
                scrollView.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etUrl.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusOnAdd()
        }
        binding.etUrl.setOnClickListener {
            focusOnAdd()
        }

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusOnSearch()
        }
        binding.etSearch.setOnClickListener {
            focusOnSearch()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}