package com.example.personalsiteblocker

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.personalsiteblocker.databinding.FragmentAppsBinding
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch

class AppsFragment : Fragment() {
    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AppsViewModel by viewModels()
    private lateinit var appsAdapter: BlocklistAdapter
    private var isKeyboardShowing = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAppsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        appsAdapter = BlocklistAdapter(isRemovalAllowed = true) { appPackage, _ ->
            viewModel.removeTempApp(appPackage)
        }

        appsAdapter.nameTransform = { packageName ->
            getAppNameFromPackage(requireContext(), packageName)
        }

        binding.rvBlockedApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvBlockedApps.adapter = appsAdapter

        setupListeners()
        setupKeyboardScroll()
        updateAppBlockerUi(viewModel.isAppBlockerActive.value)
        observeViewModel()
    }

    private fun getAppNameFromPackage(context: Context, packageName: String): String {
        val pm = context.packageManager
        return try {
            val appInfo = pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun setupListeners() {
        binding.btnAppBlockerToggle.setOnClickListener { viewModel.toggleAppBlocker() }

        binding.btnAddApp.setOnClickListener {
            val packageName = binding.etPackageName.text.toString().trim()
            if (packageName.isEmpty()) {
                Toast.makeText(requireContext(), getString(R.string.toast_package_name_empty), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            viewModel.addApp(packageName, binding.swPermanentBlock.isChecked)
            binding.etPackageName.text.clear()
            binding.swPermanentBlock.isChecked = false
            hideKeyboard()
        }

        binding.tabLayoutApps.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                viewModel.setTabIndex(tab?.position ?: 0)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.ivHelpMasterApp.setOnClickListener { showHelpDialog(getString(R.string.help_master_app_title), getString(R.string.help_msg_master_app)) }
        binding.ivHelpTargetApp.setOnClickListener { showHelpDialog(getString(R.string.help_target_app_title), getText(R.string.help_msg_target_app)) }
    }

    private fun setupKeyboardScroll() {
        val focusAction = {
            binding.svAppsRoot.postDelayed({
                val rect = Rect()
                binding.btnAddApp.getDrawingRect(rect)
                binding.svAppsRoot.offsetDescendantRectToMyCoords(binding.btnAddApp, rect)
                binding.svAppsRoot.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etPackageName.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction()
        }
        binding.etPackageName.setOnClickListener {
            focusAction()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.svAppsRoot) { _, insets ->
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                binding.svAppsRoot.post {
                    binding.svAppsRoot.smoothScrollTo(0, 0)
                }
                binding.etPackageName.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.displayedApps.collect { apps ->
                        appsAdapter.isRemovalAllowed = viewModel.selectedTabIndex.value == 0
                        appsAdapter.submitList(apps)
                    }
                }
                launch {
                    viewModel.isAppBlockerActive.collect { isActive ->
                        updateAppBlockerUi(isActive)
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

    private fun updateAppBlockerUi(isActive: Boolean) {
        val listLockActive = viewModel.isListLockActive()
        val statusText = getString(if (isActive) R.string.status_on else R.string.status_off)

        binding.tvAppBlockerStatus.text = getString(R.string.app_blocker_status, statusText)

        if (isActive) {
            binding.tvAppBlockerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnAppBlockerToggle.text = getString(R.string.disable)
            binding.btnAppBlockerToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnAppBlockerToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnAppBlockerToggle.alpha = if (listLockActive) 0.5f else 1.0f
        }
        else {
            binding.tvAppBlockerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_red))
            binding.btnAppBlockerToggle.text = getString(R.string.enable)
            binding.btnAppBlockerToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            binding.btnAppBlockerToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
            binding.btnAppBlockerToggle.alpha = 1.0f
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}