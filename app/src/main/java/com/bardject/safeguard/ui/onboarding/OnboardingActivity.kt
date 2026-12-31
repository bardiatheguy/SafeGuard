package com.bardject.safeguard.ui.onboarding

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.ActivityOnboardingBinding
import com.bardject.safeguard.ui.common.AppPermission
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class OnboardingActivity : AppCompatActivity() {

    companion object {
        private const val STATE_PAGE = "page"
    }

    private lateinit var binding: ActivityOnboardingBinding
    private val permissions = AppPermission.entries
    private var page = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.svOnboardingRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setupListeners()
        showPage(savedInstanceState?.getInt(STATE_PAGE) ?: 0)
        watchPermission()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PAGE, page)
    }

    private fun setupListeners() {
        binding.ivBack.setOnRippleClickListener { goBack() }
        binding.btnOnboardingGrant.setOnClickListener { permissions[page].request(this) }
        binding.btnOnboardingNext.setOnClickListener { goForward() }
        binding.btnOnboardingSkip.setOnClickListener { goForward() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
    }

    private fun watchPermission() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    renderButtons()
                    delay(1.seconds)
                }
            }
        }
    }

    private fun showPage(index: Int) {
        page = index
        binding.ivBack.visibility = if (index > 0) View.VISIBLE else View.INVISIBLE
        val permission = permissions[index]
        binding.ivOnboardingIcon.setImageResource(permission.iconRes)
        binding.tvOnboardingStep.text = getString(R.string.onboarding_step, index + 1, permissions.size)
        binding.tvOnboardingTitle.setText(permission.titleRes)
        binding.tvOnboardingDesc.setText(permission.descRes)
        binding.svOnboardingRoot.scrollTo(0, 0)
        renderButtons()
    }

    private fun goForward() {
        if (page < permissions.lastIndex)
            showPage(page + 1)
        else
            finish()
    }

    private fun goBack() {
        if (page > 0)
            showPage(page - 1)
        else
            finishAffinity()
    }

    private fun renderButtons() {
        val isGranted = permissions[page].isGranted(this)
        binding.btnOnboardingGrant.setText(if (isGranted) R.string.btn_granted else R.string.btn_grant_permission)
        setButtonEnabled(binding.btnOnboardingGrant, !isGranted)
        setButtonEnabled(binding.btnOnboardingNext, isGranted)
    }

    private fun setButtonEnabled(button: MaterialButton, enabled: Boolean) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1.0f else 0.5f
        button.setBackgroundColor(ContextCompat.getColor(this, if (enabled) R.color.royal_purple else R.color.surface_light))
        button.setTextColor(ContextCompat.getColor(this, if (enabled) R.color.text_on_accent else R.color.text_primary))
    }
}