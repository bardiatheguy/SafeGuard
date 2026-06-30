package com.example.personalsiteblocker

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.example.personalsiteblocker.databinding.FragmentWebsitesBinding
import java.util.Locale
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
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument(Constants.System.MIME_TYPE_TEXT)) { uri: Uri? ->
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
        setupKeyboardScroll()
        updateAccessibilityStatus()
        updateBatteryStatus()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityStatus()
        updateBatteryStatus()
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
        binding.cardAccessibilityWarning.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        binding.cardBatteryWarning.setOnClickListener {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:${requireContext().packageName}".toUri()
            }
            startActivity(intent)
        }

        binding.ivHelpBattery.setOnClickListener { showHelpDialog(getString(R.string.battery_warning_title), getString(R.string.help_msg_battery)) }
        binding.ivHelpAccessibility.setOnClickListener { showHelpDialog(getString(R.string.accessibility_warning_title), getString(R.string.help_msg_accessibility)) }
        binding.ivHelpAddSite.setOnClickListener { showHelpDialog(getString(R.string.add_protected_site_title), getText(R.string.help_msg_add_site)) }

        binding.btnAdd.setOnClickListener {
            val input = binding.etUrl.text.toString().trim().lowercase(Locale.getDefault())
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

        binding.etSearch.doOnTextChanged { text, _, _, _ ->
            viewModel.updateSearchQuery(text.toString().lowercase(Locale.getDefault()))
        }
    }

    private fun setupKeyboardScroll() {
        val focusAction = {
            binding.svWebsitesRoot.postDelayed({
                val rect = Rect()
                binding.btnAdd.getDrawingRect(rect)
                binding.svWebsitesRoot.offsetDescendantRectToMyCoords(binding.btnAdd, rect)
                binding.svWebsitesRoot.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etUrl.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction()
        }
        binding.etUrl.setOnClickListener {
            focusAction()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.svWebsitesRoot) { _, insets ->
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                binding.svWebsitesRoot.post {
                    binding.svWebsitesRoot.smoothScrollTo(0, 0)
                }
                binding.etUrl.clearFocus()
                binding.etSearch.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.displayedSites.collect { sites ->
                        blockedSitesAdapter.submitList(sites)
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

    private fun isAccessibilityServiceEnabled(): Boolean {
        val service = "${requireContext().packageName}/${MyAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(requireContext().contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabledServices?.contains(service, ignoreCase = true) == true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}