package com.example.personalsiteblocker

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.personalsiteblocker.databinding.ActivityAddCustomLockBinding

class AddCustomLockActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAddCustomLockBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddCustomLockBinding.inflate(layoutInflater)
        setContentView(binding.root)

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
}