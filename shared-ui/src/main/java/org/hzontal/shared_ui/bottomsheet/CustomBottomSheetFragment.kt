package org.hzontal.shared_ui.bottomsheet

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Pair
import android.view.*
import android.widget.FrameLayout
import androidx.annotation.*
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch
import org.hzontal.shared_ui.R
import org.hzontal.shared_ui.utils.ScreenSecurity
import java.util.*

open class CustomBottomSheetFragment : BottomSheetDialogFragment() {

    @LayoutRes
    protected var layoutRes: Int = 0

    protected lateinit var manager: FragmentManager
    private val clickers = ArrayList<Pair<Int, () -> Unit>>()
    private var backClickListener: (() -> Unit)? = null

    private var screenTag: String? = null

    @ColorRes
    private var statusBarColor: Int? = null

    @StyleRes
    protected var animationStyle: Int? = null

    private var binder: Binder<PageHolder>? = null
    private var pageHolder: PageHolder? = null
    private var isCancellable = false
    protected var isTransparent: Boolean = false
    protected var isFullscreen: Boolean = false

    /**
     * Called to init LayoutRes with ID layout.
     * Mandatory
     *
     * @param layoutRes ID layout to setContentView on CustomBottomSheetFragment Activity
     * @return Instantiated CustomBottomSheetFragment object
     */
    open fun page(@LayoutRes layoutRes: Int): CustomBottomSheetFragment {
        this.layoutRes = layoutRes
        return this
    }

    /**
     * Called to init setStatusBarColor with color Res Id.
     * Mandatory
     *
     * @param statusBarColor ColorRes
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun statusBarColor(@ColorRes statusBarColor: Int): CustomBottomSheetFragment {
        this.statusBarColor = statusBarColor
        return this
    }

    fun animate(@StyleRes animationStyle: Int): CustomBottomSheetFragment {
        this.animationStyle = animationStyle
        return this
    }

    /**
     * Called to init HashSet<Pair></Pair><Integer></Integer>, Clicker>> clickers with IDView and Clicker
     *
     * @param idRes ID View to findViewById on Activity
     * @param clicker OnClickListener
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun click(@IdRes idRes: Int, clicker: () -> Unit): CustomBottomSheetFragment {
        this.clickers.add(Pair(idRes, clicker))
        return this
    }

    /**
     * Called to init PageHolder with a View extends PageHolder Object
     *
     * @param pageHolder CustomView for bind on Message Activity
     * @param binder Interface for bind CustomView extends PageHolder
     * @param <T> CustomView Object
     * @return Instantiated CustomView
    </T> */

    @Suppress("UNCHECKED_CAST")
    fun <T : PageHolder> holder(pageHolder: T, binder: Binder<T>): CustomBottomSheetFragment {
        this.pageHolder = pageHolder
        this.binder = binder as Binder<PageHolder>
        return this
    }

    /**
     * Called to init an action for @Override BackPressed method
     *
     * @param listener OnClickListener
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun back(listener: () -> Unit): CustomBottomSheetFragment {
        this.backClickListener = listener
        return this
    }

    /**
     * Called to init screenTag for tracking
     *
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun screenTag(screenTag: String): CustomBottomSheetFragment {
        this.screenTag = screenTag
        return this
    }

    /**
     * Called to set Dialog fragment to full screen
     *
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun fullScreen(): CustomBottomSheetFragment {
        isFullscreen = true
        setStyle(DialogFragment.STYLE_NO_TITLE, R.style.AppBottomSheetDialogTheme)
        return this
    }

    /**
     * Called to set Dialog fragment background transparent
     *
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun transparentBackground(): CustomBottomSheetFragment {
        isTransparent = true
        return this
    }

    /**
     * Called to set Dialog fragment cancellable
     *
     * @return Instantiated CustomBottomSheetFragment object
     */
    fun cancellable(isCancellable: Boolean): CustomBottomSheetFragment {
        this.isCancellable = isCancellable
        return this
    }

    fun launch() {
        val tag = screenTag ?: "MESSAGE"
        showOnce(manager, tag)
    }

    fun showOnTop(): CustomBottomSheetFragment {
        setStyle(DialogFragment.STYLE_NORMAL, R.style.AppOverlayBottomSheetDialogTheme)
        return this
    }

    override fun onStart() {
        if (dialog != null && dialog!!.window != null) {
            dialog?.let {
                it.window?.let { window ->
                    if (animationStyle != null) window.attributes.windowAnimations =
                        animationStyle!!
                    if (isTransparent) window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)) else {
                        if (isFullscreen) window.setBackgroundDrawable(
                            ColorDrawable(
                                resources.getColor(
                                    R.color.dark_purple
                                )
                            )
                        )
                    }
                }
            }

        }
        super.onStart()

        if (isFullscreen) {
            val sheetContainer = requireView().parent as? ViewGroup ?: return
            sheetContainer.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
        }
    }

    override fun getTheme(): Int {
        return R.style.AppBottomSheetDialogTheme
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, R.style.AppBottomSheetDialogTheme)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        super.onCreateView(inflater, container, savedInstanceState)
        if (layoutRes == 0) {
            Handler(Looper.getMainLooper()).post {
                if (isAdded) dismissAllowingStateLoss()
            }
            return View(inflater.context)
        }
        return inflater.inflate(layoutRes, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (layoutRes == 0) return
        for (i in clickers.indices) {
            val viewClick = clickers[i]
            view.findViewById<View>(viewClick.first).setOnClickListener { viewClick.second() }
        }

        pageHolder?.let {
            it.bindView(view)
            binder?.onBind(it)
        }

        isCancelable = isCancellable
        configBackPressCallback()
        if (statusBarColor != null) applyStatusBarColor(statusBarColor!!)
    }

    private fun configBackPressCallback() {
        dialog!!.setOnKeyListener(DialogInterface.OnKeyListener { _, keyCode, _ ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                backClickListener?.invoke()
                dismiss() // Dismiss the bottom sheet when back is pressed
                return@OnKeyListener true
            }
            false
        })
    }

    private fun applyStatusBarColor(@ColorRes colorInt: Int) {
        val window = dialog?.window ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Use recommended API; avoid deprecated setStatusBarColor (Play Console edge-to-edge warning).
            WindowCompat.enableEdgeToEdge(window)
            val controller = window.insetsController
            controller?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.statusBarColor = ContextCompat.getColor(requireContext(), colorInt)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)

        // The bottom sheet lives in its own window, so the activity's FLAG_SECURE does not
        // apply to it. Set screen security explicitly on this dialog's window.
        ScreenSecurity.applyToDialog(dialog, requireContext())
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            lifecycleScope.launch {
                val bottomSheet =
                    (dialog as? BottomSheetDialog)?.findViewById<View>(R.id.design_bottom_sheet) as? FrameLayout
                bottomSheet?.let {
                    // Keep regular sheets anchored from the bottom. Forcing expanded on all sheets
                    // can make short-content sheets appear pinned at the top of the screen.
                    if (isFullscreen) {
                        BottomSheetBehavior.from(it).state = BottomSheetBehavior.STATE_EXPANDED
                    } else {
                        applyOrientation(it, resources.configuration.orientation)
                    }
                }
            }
        }

        return dialog
    }

    /** Top sheets opt out: forcing them open in landscape isn't needed. */
    protected open val expandInLandscape: Boolean = true

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFullscreen) return
        // The sheet may have been opened in portrait and rotated while open.
        dialog?.findViewById<View>(R.id.design_bottom_sheet)?.let { applyOrientation(it, newConfig.orientation) }
    }

    // In landscape the default peek height only fits the title, hiding the actions.
    private fun applyOrientation(sheet: View, orientation: Int) {
        if (!expandInLandscape) return
        val behavior = BottomSheetBehavior.from(sheet)
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            behavior.skipCollapsed = true
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
        } else {
            behavior.skipCollapsed = false
        }
    }

    companion object {
        /**
         * Called to init CustomBottomSheetFragment object with fragmentManager.
         * Mandatory
         *
         * @param fragmentManager Object used to launch CustomBottomSheetFragment
         * @return Instantiated CustomBottomSheetFragment object
         */
        fun with(fragmentManager: FragmentManager): CustomBottomSheetFragment {
            val process = CustomBottomSheetFragment()
            process.manager = fragmentManager
            return process
        }
    }
}


