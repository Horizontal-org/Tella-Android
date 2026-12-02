package org.horizontal.tella.mobile.views.custom

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatTextView
import org.horizontal.tella.mobile.R

class CameraStatusBadgeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val hideRunnable = Runnable { hide() }

    fun show(@StringRes textRes: Int, active: Boolean) {
        show(context.getString(textRes), active)
    }

    fun show(text: CharSequence, active: Boolean) {
        removeCallbacks(hideRunnable)
        animate().cancel()
        this.text = text
        setBackgroundResource(
            if (active) R.drawable.camera_feedback_on else R.drawable.camera_feedback_off
        )
        if (visibility != View.VISIBLE) {
            alpha = 0f
            visibility = View.VISIBLE
        }
        animate().alpha(1f).setDuration(FADE_DURATION_MS).start()
        postDelayed(hideRunnable, DISPLAY_DURATION_MS)
    }

    fun hide() {
        removeCallbacks(hideRunnable)
        animate().cancel()
        animate().alpha(0f).setDuration(FADE_DURATION_MS)
            .withEndAction { visibility = View.GONE }
            .start()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hideRunnable)
        animate().cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val FADE_DURATION_MS = 150L
        const val DISPLAY_DURATION_MS = 1500L
    }
}
