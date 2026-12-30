package com.bardject.safeguard.ui.websites

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.core.widget.NestedScrollView

class HeaderScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : NestedScrollView(context, attrs) {

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray, type: Int) {
        if (dy > 0 && canScrollVertically(1)) {
            val start = scrollY
            scrollBy(0, dy)
            consumed[1] = scrollY - start
        }
        else
            super.onNestedPreScroll(target, dx, dy, consumed, type)
    }
}