package com.bardject.safeguard.ui.locks

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.ActivityAddCustomLockBinding
import com.bardject.safeguard.ui.picker.AppPickerActivity

class AddCustomLockActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAddCustomLockBinding
    private var isKeyboardShowing = false
    private val appPickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val name = result.data?.getStringExtra(Constants.Intents.EXTRA_PICKED_APP_NAME) ?: return@registerForActivityResult
            val packageName = result.data?.getStringExtra(Constants.Intents.EXTRA_PICKED_APP_PACKAGE) ?: return@registerForActivityResult
            binding.etCustomLockName.setText(name)
            binding.etCustomLockPackage.setText(packageName)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddCustomLockBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvCustomLockPackageHintDesc.movementMethod = LinkMovementMethod.getInstance()
        setupListeners()
        setupKeyboardScroll()
    }

    private fun setupListeners() {
        binding.ivPickApp.setOnClickListener {
            appPickerLauncher.launch(Intent(this, AppPickerActivity::class.java))
        }

        binding.btnAddCustomLockCancel.setOnClickListener { finish() }

        binding.btnAddCustomLockConfirm.setOnClickListener {
            val name = binding.etCustomLockName.text.toString().trim()
            val packageName = binding.etCustomLockPackage.text.toString().trim()

            if (name.isEmpty()) {
                Toast.makeText(this, getString(R.string.toast_custom_lock_name_empty), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (packageName.isEmpty()) {
                Toast.makeText(this, getString(R.string.toast_package_name_empty), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            setResult(RESULT_OK, Intent().apply {
                putExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_NAME, name)
                putExtra(Constants.Intents.EXTRA_CUSTOM_LOCK_PACKAGE, packageName)
            })
            finish()
        }
    }

    private fun setupKeyboardScroll() {
        val focusAction = {
            binding.svAddCustomLockRoot.postDelayed({
                val rect = Rect()
                binding.btnAddCustomLockConfirm.getDrawingRect(rect)
                binding.svAddCustomLockRoot.offsetDescendantRectToMyCoords(binding.btnAddCustomLockConfirm, rect)
                binding.svAddCustomLockRoot.smoothScrollTo(0, rect.bottom + 50)
            }, 300)
        }

        binding.etCustomLockName.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction()
        }
        binding.etCustomLockName.setOnClickListener {
            focusAction()
        }

        binding.etCustomLockPackage.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus)
                focusAction()
        }
        binding.etCustomLockPackage.setOnClickListener {
            focusAction()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.svAddCustomLockRoot) { _, insets ->
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardShowing && !imeVisible) {
                binding.svAddCustomLockRoot.post {
                    binding.svAddCustomLockRoot.smoothScrollTo(0, 0)
                }
                binding.etCustomLockName.clearFocus()
                binding.etCustomLockPackage.clearFocus()
            }
            isKeyboardShowing = imeVisible
            insets
        }
    }
}