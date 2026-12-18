package org.horizontal.tella.mobile.views.custom

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.ui.StyledPlayerView

class ZoomablePlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : StyledPlayerView(context, attrs, defStyleAttr) {

    private val contentFrame: View? =
        findViewById(com.google.android.exoplayer2.ui.R.id.exo_content_frame)
    private var scale = MIN_SCALE
    private var translateX = 0f
    private var translateY = 0f
    private var multiTouchGesture = false
    private var zoomAnimator: ValueAnimator? = null

    val isZoomed: Boolean
        get() = scale > MIN_SCALE

    val displayedContentRect: RectF?
        get() {
            val frame = contentFrame?.takeIf { it.width > 0 && it.height > 0 } ?: return null
            val rect = Rect(0, 0, frame.width, frame.height)
            offsetDescendantRectToMyCoords(frame, rect)
            return RectF(rect)
        }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                cancelAnimation()
                return contentFrame != null
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                if (factor.isNaN() || factor.isInfinite()) return false
                val nextScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
                zoomBy(nextScale / scale, detector.focusX, detector.focusY)
                return true
            }
        }).apply { isQuickScaleEnabled = false }

    private val tapDetector =
        GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                performClick()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (contentFrame == null) return false
                animateZoomTo(if (isZoomed) MIN_SCALE else DOUBLE_TAP_SCALE, e.x, e.y)
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (!isZoomed || multiTouchGesture || scaleDetector.isInProgress) return false
                translateX -= distanceX
                translateY -= distanceY
                applyTransform()
                return true
            }
        })

    init {
        contentFrame?.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                resetZoom()
            } else if (left != oldLeft || top != oldTop) {
                applyTransform()
            }
        }
    }

    override fun setPlayer(player: Player?) {
        if (player !== this.player) resetZoom()
        super.setPlayer(player)
    }

    private var orientation = resources.configuration.orientation

    // Pan offsets are only valid for the old size. Not onSizeChanged: toggling system bars resizes too.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.orientation != orientation) {
            orientation = newConfig.orientation
            resetZoom()
        }
    }

    fun resetZoom() {
        cancelAnimation()
        scale = MIN_SCALE
        translateX = 0f
        translateY = 0f
        applyTransform()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) return true
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> multiTouchGesture = false
            MotionEvent.ACTION_POINTER_DOWN -> multiTouchGesture = true
        }
        parent?.requestDisallowInterceptTouchEvent(
            isZoomed || multiTouchGesture || event.pointerCount > 1
        )
        scaleDetector.onTouchEvent(event)
        tapDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        cancelAnimation()
        super.onDetachedFromWindow()
    }

    private fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
        val frame = contentFrame ?: return
        val centerX = frame.left + frame.width / 2f + translateX
        val centerY = frame.top + frame.height / 2f + translateY
        translateX += (centerX - focusX) * (factor - 1f)
        translateY += (centerY - focusY) * (factor - 1f)
        scale *= factor
        applyTransform()
    }

    private fun animateZoomTo(targetScale: Float, focusX: Float, focusY: Float) {
        cancelAnimation()
        zoomAnimator = ValueAnimator.ofFloat(scale, targetScale).apply {
            duration = ZOOM_ANIMATION_DURATION
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                zoomBy((it.animatedValue as Float) / scale, focusX, focusY)
            }
            start()
        }
    }

    private fun cancelAnimation() {
        zoomAnimator?.removeAllUpdateListeners()
        zoomAnimator?.cancel()
        zoomAnimator = null
    }

    private fun applyTransform() {
        val frame = contentFrame ?: return
        if (scale <= MIN_SCALE) {
            scale = MIN_SCALE
            translateX = 0f
            translateY = 0f
        } else {
            translateX = clampTranslation(
                translateX, frame.left + frame.width / 2f, frame.width * scale, width.toFloat()
            )
            translateY = clampTranslation(
                translateY, frame.top + frame.height / 2f, frame.height * scale, height.toFloat()
            )
        }
        frame.scaleX = scale
        frame.scaleY = scale
        frame.translationX = translateX
        frame.translationY = translateY
    }

    private fun clampTranslation(
        translation: Float,
        baseCenter: Float,
        scaledSize: Float,
        viewSize: Float
    ): Float {
        if (scaledSize <= viewSize) return viewSize / 2f - baseCenter
        val min = viewSize - scaledSize / 2f - baseCenter
        val max = scaledSize / 2f - baseCenter
        return translation.coerceIn(min, max)
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 4f
        private const val DOUBLE_TAP_SCALE = 2.5f
        private const val ZOOM_ANIMATION_DURATION = 250L
    }
}
