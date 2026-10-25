package com.bardject.safeguard.ui.picker

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bardject.safeguard.Constants
import com.bardject.safeguard.databinding.ActivityAppPickerBinding
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import kotlinx.coroutines.launch

class AppPickerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAppPickerBinding
    private val viewModel: AppPickerViewModel by viewModels()
    private lateinit var appsAdapter: AppPickerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.llAppPickerRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        appsAdapter = AppPickerAdapter { app -> pickApp(app) }
        binding.rvApps.layoutManager = LinearLayoutManager(this)
        binding.rvApps.adapter = appsAdapter

        binding.ivBack.setOnRippleClickListener { finish() }

        binding.etSearch.doOnTextChanged { text, _, _, _ ->
            viewModel.updateSearchQuery(text?.toString().orEmpty().trim())
        }

        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.displayedApps.collect { apps ->
                    appsAdapter.submitList(apps)

                    val noMatches = apps.isEmpty() && binding.etSearch.text.isNotEmpty()
                    binding.tvEmptyState.visibility = if (noMatches) View.VISIBLE else View.GONE
                    binding.rvApps.visibility = if (noMatches) View.GONE else View.VISIBLE
                }
            }
        }
    }

    private fun pickApp(app: InstalledApp) {
        setResult(RESULT_OK, Intent().apply {
            putExtra(Constants.Intents.EXTRA_PICKED_APP_NAME, app.label)
            putExtra(Constants.Intents.EXTRA_PICKED_APP_PACKAGE, app.packageName)
        })
        finish()
    }
}