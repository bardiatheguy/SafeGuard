package com.example.personalsiteblocker

import android.content.Context
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.personalsiteblocker.databinding.FragmentAppsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch

class AppsFragment : Fragment() {

    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AppsViewModel by viewModels()
    private lateinit var appsAdapter: BlocklistAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAppsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        appsAdapter = BlocklistAdapter(isRemovalAllowed = true) { appPackage, _ ->
            viewModel.removeTempApp(appPackage)
        }

        binding.rvBlockedApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvBlockedApps.adapter = appsAdapter

        setupListeners()
        updateAppBlockerUi(viewModel.isAppBlockerActive.value)
        observeViewModel()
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
                val index = tab?.position ?: 0
                viewModel.setTabIndex(index)
                appsAdapter.isRemovalAllowed = (index == 0)
                appsAdapter.notifyItemRangeChanged(0, appsAdapter.itemCount)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.ivHelpMasterApp.setOnClickListener { showHelpDialog(getString(R.string.help_master_app_title), getString(R.string.help_msg_master_app)) }
        binding.ivHelpTargetApp.setOnClickListener { showHelpDialog(getString(R.string.help_target_app_title), getText(R.string.help_msg_target_app)) }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.displayedApps.collect { apps ->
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
        val prefs = requireContext().getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
        val listLockActive = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L) > System.currentTimeMillis()
        val statusText = getString(if (isActive) R.string.status_on else R.string.status_off)

        binding.tvAppBlockerStatus.text = getString(R.string.app_blocker_status, statusText)

        if (isActive) {
            binding.tvAppBlockerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            binding.btnAppBlockerToggle.text = getString(R.string.disable)
            binding.btnAppBlockerToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_light))
            binding.btnAppBlockerToggle.alpha = if (listLockActive) 0.5f else 1.0f
        }
        else {
            binding.tvAppBlockerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_red))
            binding.btnAppBlockerToggle.text = getString(R.string.enable)
            binding.btnAppBlockerToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            binding.btnAppBlockerToggle.alpha = 1.0f
        }
    }

    private fun showHelpDialog(title: String, message: CharSequence) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(getString(R.string.btn_got_it), null)
            .show()
        dialog.findViewById<TextView>(android.R.id.message)?.movementMethod = LinkMovementMethod.getInstance()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}