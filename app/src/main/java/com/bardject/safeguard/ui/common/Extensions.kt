package com.bardject.safeguard.ui.common

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.data.AppLockManager
import com.bardject.safeguard.databinding.DialogAppBinding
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
    requireActivity().showAppDialog(
        title = title,
        message = message,
        positiveText = getString(R.string.btn_got_it),
        iconRes = R.drawable.ic_help_circle
    )
}

fun Activity.showAppDialog(
    title: String,
    message: CharSequence,
    positiveText: String,
    negativeText: String? = null,
    @DrawableRes iconRes: Int = R.drawable.ic_warning,
    contentView: View? = null,
    dismissOnPositive: Boolean = true,
    onPositive: (Dialog) -> Unit = {}
) {
    val binding = DialogAppBinding.inflate(layoutInflater)
    binding.ivDialogIcon.setImageResource(iconRes)
    binding.tvDialogTitle.text = title
    binding.tvDialogMessage.text = message
    binding.tvDialogMessage.movementMethod = LinkMovementMethod.getInstance()
    binding.btnDialogPositive.text = positiveText
    if (contentView != null) {
        binding.flDialogContent.addView(contentView, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        binding.flDialogContent.visibility = View.VISIBLE
    }

    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(binding.root)
    dialog.window?.apply {
        setBackgroundDrawable(
            InsetDrawable(
                Color.TRANSPARENT.toDrawable(),
                (16 * resources.displayMetrics.density).toInt()
            )
        )
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(0.32f)
        setLayout(
            minOf(resources.displayMetrics.widthPixels, (480 * resources.displayMetrics.density).toInt()),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    binding.btnDialogPositive.setOnClickListener {
        if (dismissOnPositive)
            dialog.dismiss()
        onPositive(dialog)
    }
    if (negativeText != null) {
        binding.btnDialogNegative.text = negativeText
        binding.btnDialogNegative.visibility = View.VISIBLE
        binding.btnDialogNegative.setOnClickListener { dialog.dismiss() }
    }

    dialog.show()
    blurBackground(dialog)
}

private fun Activity.blurBackground(dialog: Dialog) {
    val content = findViewById<ViewGroup>(android.R.id.content)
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

        val overlay = ImageView(this).apply {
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

fun Context.copyToClipboard(text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    @Suppress("UsePropertyAccessSyntax")
    clipboard.setPrimaryClip(ClipData.newPlainText("item", text))
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2)
        Toast.makeText(this, getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
}
