package com.bardject.safeguard.ui.apps

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentAppsBinding
import com.bardject.safeguard.ui.common.BlocklistAdapter
import com.bardject.safeguard.ui.common.getReadableAppName
import com.bardject.safeguard.ui.common.hideKeyboard
import com.bardject.safeguard.ui.common.showHelpDialog
import com.bardject.safeguard.ui.common.showToast
import com.bardject.safeguard.ui.picker.AppPickerActivity
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch
import kotlin.math.abs

class AppsFragment : Fragment() {
    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AppsViewModel by viewModels()
    private lateinit var appsAdapter: BlocklistAdapter
    private var isKeyboardShowing = false
    private val appPickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val packageName = result.data?.getStringExtra(Constants.Intents.EXTRA_PICKED_APP_PACKAGE) ?: return@registerForActivityResult
            binding.etPackageName.setText(packageName)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAppsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupTabSwipe()
        setupListeners()
        setupKeyboardScroll()

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, 0, 0, imeInsets.bottom)

            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                binding.nsvHeaderContainerApps.post {
                    binding.nsvHeaderContainerApps.smoothScrollTo(0, 0)
                }
                binding.etPackageName.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }

        updateAppBlockerUi(viewModel.isAppBlockerActive.value)
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadApps()
    }

    private fun setupRecyclerView() {
        appsAdapter = BlocklistAdapter(isRemovalAllowed = true) { appPackage, _ ->
            viewModel.removeTempApp(appPackage)
        }

        appsAdapter.nameTransform = { packageName ->
            requireContext().getReadableAppName(packageName)
        }

        binding.rvBlockedApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvBlockedApps.adapter = appsAdapter
    }

    private fun setupTabSwipe() {
        val minDistance = 80 * resources.displayMetrics.density
        val detector =
            GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    if (e1 == null)
                        return false

                    val dx = e2.x - e1.x
                    val dy = e2.y - e1.y
                    if (abs(dx) < minDistance || abs(dx) < abs(dy) * 2)
                        return false

                    val tabs = binding.tabLayoutApps
                    val target = (tabs.selectedTabPosition + (if (dx < 0) 1 else -1) + tabs.tabCount) % tabs.tabCount
                    tabs.getTabAt(target)?.select()
                    return true
                }
            })

        binding.rvBlockedApps.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                detector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun setupListeners() {
        binding.ivPickApp.setOnClickListener {
            hideKeyboard()
            appPickerLauncher.launch(Intent(requireContext(), AppPickerActivity::class.java))
        }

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

        binding.ivHelpMasterApp.setOnClickListener { showHelpDialog(getString(R.string.help_master_app_title), getString(
            R.string.help_msg_master_app)) }
        binding.ivHelpTargetApp.setOnClickListener { showHelpDialog(getString(R.string.help_target_app_title), getText(
            R.string.help_msg_target_app)) }

        binding.etPackageName.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                binding.btnAddApp.performClick()
                true
            }
            else
                false
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.displayedApps.collect { apps ->
                        appsAdapter.isRemovalAllowed = viewModel.selectedTabIndex.value == 0
                        appsAdapter.submitList(null) {
                            appsAdapter.submitList(apps) {
                                appsAdapter.notifyDataSetChanged()
                                binding.rvBlockedApps.post {
                                    binding.rvBlockedApps.invalidate()
                                    binding.rvBlockedApps.requestLayout()
                                }
                            }
                        }
                    }
                }
                launch {
                    viewModel.isAppBlockerActive.collect { isActive ->
                        updateAppBlockerUi(isActive)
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
            binding.tvAppBlockerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            binding.btnAppBlockerToggle.text = getString(R.string.enable)
            binding.btnAppBlockerToggle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.royal_purple))
            binding.btnAppBlockerToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_accent))
            binding.btnAppBlockerToggle.alpha = 1.0f
        }
    }

    private fun setupKeyboardScroll() {
        val scrollView = binding.nsvHeaderContainerApps
        val focusAction = {
            scrollView.postDelayed({
                val rect = Rect()
                binding.btnAddApp.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(binding.btnAddApp, rect)
                scrollView.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etPackageName.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction()
        }
        binding.etPackageName.setOnClickListener {
            focusAction()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}