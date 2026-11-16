package com.bardject.safeguard.ui.common

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.databinding.DialogHelpBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

fun Fragment.hideKeyboard() {
    requireActivity().currentFocus?.let {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(it.windowToken, 0)
    }
}

fun Fragment.showHelpDialog(title: String, message: CharSequence) {
    val binding = DialogHelpBinding.inflate(layoutInflater)
    binding.tvHelpTitle.text = title
    binding.tvHelpMessage.text = message
    binding.tvHelpMessage.movementMethod = LinkMovementMethod.getInstance()

    val dialog = Dialog(requireContext())
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(binding.root)
    dialog.window?.apply {
        setBackgroundDrawableResource(android.R.color.transparent)
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(0.32f)
        setLayout(
            minOf(resources.displayMetrics.widthPixels, (480 * resources.displayMetrics.density).toInt()),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }
    binding.btnGotIt.setOnClickListener { dialog.dismiss() }
    dialog.show()
    blurBackground(dialog)
}

private fun Fragment.blurBackground(dialog: Dialog) {
    val content = requireActivity().findViewById<ViewGroup>(android.R.id.content)
    val radius = 7 * resources.displayMetrics.density

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        content.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        dialog.setOnDismissListener { content.setRenderEffect(null) }
    }
    else {
        val shrink = 1f / (radius * 2)
        val snapshot = runCatching {
            createBitmap((content.width * shrink).toInt(), (content.height * shrink).toInt()).applyCanvas {
                scale(shrink, shrink)
                content.draw(this)
            }
        }.getOrNull() ?: return

        val overlay = ImageView(requireContext()).apply {
            setImageBitmap(snapshot)
            scaleType = ImageView.ScaleType.FIT_XY
        }
        content.addView(overlay, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dialog.setOnDismissListener { content.removeView(overlay) }
    }
}

fun View.setOnRippleClickListener(delayMillis: Long = 150, action: () -> Unit) {
    setOnClickListener { view ->
        view.isEnabled = false

        view.findViewTreeLifecycleOwner()?.lifecycleScope?.launch {
            delay(delayMillis.milliseconds)
            action()
            view.isEnabled = true
        }
    }
}

fun Context.getReadableAppName(packageName: String): String {
    return try {
        val appInfo = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    }
    catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}

fun Context.blockerPrefs(): SharedPreferences =
    getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)

fun Context.appLockPrefs(): SharedPreferences =
    getSharedPreferences(Constants.Prefs.APP_LOCK, Context.MODE_PRIVATE)

fun Activity.updateScreenshotBlock() {
    if (AppLockManager.isScreenshotBlockEnabled(appLockPrefs()))
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

fun Fragment.showToast(message: String) {
    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
}

fun FragmentActivity.showBiometricPrompt(onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onSuccess()
        }
    }
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(getString(R.string.biometric_prompt_title))
        .setNegativeButtonText(getString(R.string.cancel))
        .setAllowedAuthenticators(AppLockManager.AUTHENTICATORS)
        .build()
    BiometricPrompt(this, ContextCompat.getMainExecutor(this), callback).authenticate(promptInfo)
}
