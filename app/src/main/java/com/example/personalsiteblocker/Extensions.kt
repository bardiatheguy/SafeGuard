package com.example.personalsiteblocker

import android.content.Context
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
    val dialog = MaterialAlertDialogBuilder(requireContext())
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton(getString(R.string.btn_got_it), null)
        .show()
    dialog.findViewById<TextView>(android.R.id.message)?.movementMethod = LinkMovementMethod.getInstance()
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