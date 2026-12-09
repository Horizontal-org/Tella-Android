package org.horizontal.tella.mobile.views.custom

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs

/** Coordinates downward and pinch-in dismissal, and resistance at the ends of the horizontal pager. */
class SwipeDismissLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    var canStartDismiss: () -> Boolean = { true }
    var canStartPinchDismiss: () -> Boolean = { canStartDismiss() }
    /** True only when this physical drag direction has no neighbouring page. */
    var canStartEdgeSwipe: (deltaX: Float) -> Boolean = { false }
    var onDismissProgress: (Float) -> Unit = {}
    var onDismiss: () -> Unit = {}
    var onDragStateChanged: (dragging: Boolean) -> Unit = {}
    var onPinchStateChanged: (active: Boolean) -> Unit = {}
    var pinchExitBounds: () -> ExitBounds? = { null }
    var onPinchDismiss: () -> Unit = { onDismiss() }

    class ExitBounds(val contentInTarget: RectF, val destinationOnScreen: Rect)

    private enum class Drag { NONE, DISMISS, EDGE }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val flingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 6
    private var velocityTracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var drag = Drag.NONE
    private var multiTouchGesture = false
    private var finishing = false
    private var pinchDismissing = false
    private var pinchStartSpan = 0f
    private var pinchScale = 1f
    private var pinchSessionActive = false

    private val pinchDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                val minStartSpan = minOf(width, height) * PINCH_MIN_START_SPAN
                pinchDismissing = !finishing && drag == Drag.NONE &&
                        detector.currentSpan >= minStartSpan && canStartPinchDismiss()
                if (pinchDismissing) {
                    target?.animate()?.cancel()
                    target?.animate()?.setUpdateListener(null)
                    pinchStartSpan = detector.currentSpan
                    pinchScale = 1f
                    onDragStateChanged(true)
                    if (!pinchSessionActive) {
                        pinchSessionActive = true
                        onPinchStateChanged(true)
                    }
                }
                return pinchDismissing
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!pinchDismissing || pinchStartSpan <= 0f) return false
                pinchScale = (detector.currentSpan / pinchStartSpan).coerceIn(PINCH_MIN_SCALE, 1f)
                target?.scaleX = pinchScale
                target?.scaleY = pinchScale
                onDismissProgress(pinchProgress)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                if (!pinchDismissing) return
                pinchDismissing = false
                if (pinchScale <= PINCH_DISMISS_SCALE) animatePinchOut()
                else animateBack(true, ::endPinchSession)
            }
        }).apply { isQuickScaleEnabled = false }

    private val pinchProgress: Float
        get() = ((1f - pinchScale) / (1f - PINCH_DISMISS_SCALE)).coerceIn(0f, 1f)

    private val target: View?
        get() = if (childCount > 0) getChildAt(0) else null

    private val dismissThreshold: Float
        get() = (height / 4f).coerceAtLeast(1f)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Track all pointers even while a zooming child disallows interception. Lifting a
        // finger from a pinch must never turn the remainder into a dismiss or page swipe.
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> multiTouchGesture = false
            MotionEvent.ACTION_POINTER_DOWN -> multiTouchGesture = true
        }
        if (!finishing) pinchDismissDetectorFeed(ev)
        val handled = if (finishing) true else super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            recycleTracker()
        }
        return handled
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetPosition()
                downX = ev.x
                downY = ev.y
                drag = Drag.NONE
                recycleTracker()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                if (multiTouchGesture || ev.pointerCount != 1) return false
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (drag == Drag.NONE) {
                    drag = when {
                        dy > touchSlop && dy > abs(dx) * AXIS_BIAS && canStartDismiss() -> Drag.DISMISS
                        abs(dx) > touchSlop && abs(dx) > abs(dy) * AXIS_BIAS &&
                            canStartEdgeSwipe(dx) -> Drag.EDGE
                        else -> Drag.NONE
                    }
                    if (drag != Drag.NONE) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        if (drag == Drag.DISMISS) onDragStateChanged(true)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> recycleTracker()
        }
        return drag != Drag.NONE
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (drag == Drag.NONE) return super.onTouchEvent(ev)
        velocityTracker?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> endDrag(dismiss = false)
            MotionEvent.ACTION_MOVE -> {
                if (drag == Drag.EDGE) {
                    val limit = width * EDGE_LIMIT
                    target?.translationX = ((ev.x - downX) * EDGE_RESISTANCE).coerceIn(-limit, limit)
                } else {
                    val dy = (ev.y - downY).coerceAtLeast(0f)
                    target?.translationY = dy
                    updateDismissProgress()
                }
            }

            MotionEvent.ACTION_UP -> {
                velocityTracker?.computeCurrentVelocity(1000)
                val velocityY = velocityTracker?.yVelocity ?: 0f
                val velocityX = velocityTracker?.xVelocity ?: 0f
                val dy = target?.translationY ?: 0f
                val flingDown = dy > touchSlop * 2 && velocityY > flingVelocity && velocityY > abs(velocityX)
                endDrag(dismiss = drag == Drag.DISMISS && (dy > dismissThreshold || flingDown))
            }
        }
        return true
    }

    private fun pinchDismissDetectorFeed(ev: MotionEvent) {
        pinchDetector.onTouchEvent(ev)
        if (pinchDismissing && ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            pinchDismissing = false
            animateBack(true, ::endPinchSession)
        }
    }

    private fun endPinchSession() {
        if (!pinchSessionActive) return
        pinchSessionActive = false
        onPinchStateChanged(false)
    }

    private fun animatePinchOut() {
        finishing = true
        val view = target ?: return onPinchDismiss()
        val animator = view.animate()
            .setDuration(PINCH_EXIT_DURATION)
            .setInterpolator(DecelerateInterpolator())
        val bounds = pinchExitBounds()?.takeIf {
            !it.contentInTarget.isEmpty && !it.destinationOnScreen.isEmpty
        }
        if (bounds == null) {
            animator.scaleX(PINCH_EXIT_SCALE)
                .scaleY(PINCH_EXIT_SCALE)
                .alpha(0f)
                .setUpdateListener { onDismissProgress(1f) }
        } else {
            val location = IntArray(2)
            getLocationOnScreen(location)
            val destination = RectF(bounds.destinationOnScreen).apply {
                offset(-location[0].toFloat(), -location[1].toFloat())
            }
            val content = RectF(bounds.contentInTarget).apply {
                offset(view.left.toFloat(), view.top.toFloat())
            }
            view.clipBounds = Rect().also { bounds.contentInTarget.round(it) }
            val scale = minOf(
                destination.width() / content.width(),
                destination.height() / content.height()
            )
            val pivotX = view.left + view.pivotX
            val pivotY = view.top + view.pivotY
            animator.scaleX(scale)
                .scaleY(scale)
                .translationX(destination.centerX() - pivotX - scale * (content.centerX() - pivotX))
                .translationY(destination.centerY() - pivotY - scale * (content.centerY() - pivotY))
                .setUpdateListener {
                    onDismissProgress(1f)
                    view.alpha = 1f - ((it.animatedFraction - PINCH_EXIT_FADE_START) /
                            (1f - PINCH_EXIT_FADE_START)).coerceIn(0f, 1f)
                }
        }
        animator.withEndAction { onPinchDismiss() }.start()
    }

    private fun endDrag(dismiss: Boolean) {
        val wasDismissing = drag == Drag.DISMISS
        drag = Drag.NONE
        recycleTracker()
        parent?.requestDisallowInterceptTouchEvent(false)
        if (dismiss) animateOut() else animateBack(wasDismissing)
    }

    private fun updateDismissProgress() {
        val progress = ((target?.translationY ?: 0f) / dismissThreshold).coerceIn(0f, 1f)
        target?.scaleX = 1f - progress * DISMISS_SCALE
        target?.scaleY = 1f - progress * DISMISS_SCALE
        onDismissProgress(progress)
    }

    private fun animateOut() {
        finishing = true
        val view = target ?: return onDismiss()
        view.animate()
            .translationY(height.toFloat())
            .scaleX(1f - DISMISS_SCALE)
            .scaleY(1f - DISMISS_SCALE)
            .setDuration(ANIMATION_DURATION)
            .setUpdateListener { onDismissProgress(1f) }
            .withEndAction { onDismiss() }
            .start()
    }

    private fun animateBack(wasDismissing: Boolean, onEnd: () -> Unit = {}) {
        val view = target ?: return
        view.animate()
            .translationX(0f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ANIMATION_DURATION)
            .setInterpolator(DecelerateInterpolator())
            .setUpdateListener { if (wasDismissing) updateDismissProgress() }
            .withEndAction {
                if (wasDismissing) {
                    onDismissProgress(0f)
                    onDragStateChanged(false)
                }
                onEnd()
            }
            .start()
    }

    private fun resetPosition() {
        target?.apply {
            animate().cancel()
            animate().setUpdateListener(null)
            translationX = 0f
            translationY = 0f
            alpha = 1f
            clipBounds = null
            scaleX = 1f
            scaleY = 1f
        }
        onDismissProgress(0f)
        onDragStateChanged(false)
        if (!finishing) endPinchSession()
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    override fun onDetachedFromWindow() {
        resetPosition()
        recycleTracker()
        drag = Drag.NONE
        pinchDismissing = false
        parent?.requestDisallowInterceptTouchEvent(false)
        super.onDetachedFromWindow()
    }

    companion object {
        private const val ANIMATION_DURATION = 200L
        private const val AXIS_BIAS = 1.5f
        private const val EDGE_RESISTANCE = 0.28f
        private const val EDGE_LIMIT = 0.16f
        private const val DISMISS_SCALE = 0.15f
        private const val PINCH_MIN_START_SPAN = 0.4f
        private const val PINCH_MIN_SCALE = 0.4f
        private const val PINCH_DISMISS_SCALE = 0.75f
        private const val PINCH_EXIT_SCALE = 0.2f
        private const val PINCH_EXIT_DURATION = 280L
        private const val PINCH_EXIT_FADE_START = 0.7f
    }
}
