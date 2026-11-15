package com.bardject.safeguard.ui.warning

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.ActivityWarningBinding
import com.bardject.safeguard.ui.common.blockerPrefs

class WarningActivity : AppCompatActivity() {
    private lateinit var binding: ActivityWarningBinding
    private var warningTimer: CountDownTimer? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWarningBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val isAppBlock = intent.getBooleanExtra(Constants.Intents.EXTRA_IS_APP_BLOCK, false)
        val browserPackageName = intent.getStringExtra(Constants.Intents.EXTRA_BROWSER_PACKAGE)

        if (isAppBlock)
            binding.tvWarningTitle.setText(R.string.warning_app_blocked_title)

        val blockingPrefs = blockerPrefs()
        val customMessage = blockingPrefs.getString(Constants.Keys.CUSTOM_BLOCK_MESSAGE, "").orEmpty()
        if (customMessage.isNotEmpty())
            binding.tvWarningTitle.text = customMessage

        binding.tvCountdown.text = getString(R.string.warning_close, 5L)
        warningTimer = object : CountDownTimer(5000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                binding.tvCountdown.text = getString(R.string.warning_close, millisUntilFinished / 1000 + 1)
            }

            override fun onFinish() {
                binding.tvCountdown.visibility = View.GONE
                binding.btnClose.isEnabled = true
                binding.btnClose.setBackgroundColor(getColor(R.color.error_red))
                binding.btnClose.setTextColor(getColor(R.color.text_on_accent))
            }
        }.start()

        binding.btnClose.setOnClickListener {
            if (isAppBlock)
                goHome()
            else
                openSafePage(browserPackageName)
            finish()
        }


        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {

                Toast.makeText(this@WarningActivity, getString(R.string.toast_cannot_go_back), Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun openSafePage(browserPackageName: String?) {
        val safeUrl = blockerPrefs().getString(Constants.Keys.CUSTOM_SAFE_URL, "").orEmpty()
            .ifEmpty { Constants.System.SAFE_URL }
        val handled = browserPackageName?.let { pkg ->
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_VIEW, safeUrl.toUri())
                        .setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
        }
            ?: false

        if (!handled) {
            Toast.makeText(this, getString(R.string.toast_browser_error), Toast.LENGTH_SHORT)
                .show()
            goHome()
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        warningTimer?.cancel()
    }
}