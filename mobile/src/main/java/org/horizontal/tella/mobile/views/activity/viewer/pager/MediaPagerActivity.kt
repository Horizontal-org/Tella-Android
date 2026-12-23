package org.horizontal.tella.mobile.views.activity.viewer.pager

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.hzontal.tella_vault.Metadata
import com.hzontal.tella_vault.VaultFile
import dagger.hilt.android.AndroidEntryPoint
import org.hzontal.shared_ui.bottomsheet.BottomSheetUtils
import org.hzontal.shared_ui.utils.DialogUtils
import org.horizontal.tella.mobile.MyApplication
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.bus.event.MediaFileDeletedEvent
import org.horizontal.tella.mobile.bus.event.VaultFileRenameEvent
import org.horizontal.tella.mobile.databinding.ActivityMediaPagerBinding
import org.horizontal.tella.mobile.util.configureAppBar
import org.horizontal.tella.mobile.views.activity.MetadataViewerActivity
import org.horizontal.tella.mobile.views.activity.viewer.PermissionsActionsHelper.initContracts
import org.horizontal.tella.mobile.views.activity.viewer.SharedMediaFileViewModel
import org.horizontal.tella.mobile.views.activity.viewer.MediaFileExportStatus
import org.horizontal.tella.mobile.views.activity.viewer.ViewerExportController
import org.horizontal.tella.mobile.views.activity.viewer.VaultActionsHelper.observeVerificationMetadataSave
import org.horizontal.tella.mobile.views.activity.viewer.VaultActionsHelper.showVaultActionsDialog
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.ViewerPageFragment
import org.horizontal.tella.mobile.views.base_ui.BaseLockActivity
import org.horizontal.tella.mobile.views.custom.SwipeDismissLayout
import org.horizontal.tella.mobile.views.fragment.vault.edit.VaultEditFragment

@AndroidEntryPoint
class MediaPagerActivity : BaseLockActivity(), ViewerHost {

    companion object {
        private const val EXTRA_SOURCE = "viewer_source"
        private const val EXTRA_CONFIG = "viewer_config"
        private const val EXTRA_START_FILE_ID = "viewer_start_file_id"
        private const val EXTRA_EXIT_TARGET = "viewer_exit_target"

        fun intent(
            context: Context,
            source: ViewerSource,
            config: ViewerConfig,
            startFileId: String?,
            exitTargetToken: String? = null
        ): Intent = Intent(context, MediaPagerActivity::class.java)
            .putExtra(EXTRA_SOURCE, source)
            .putExtra(EXTRA_CONFIG, config)
            .putExtra(EXTRA_START_FILE_ID, startFileId)
            .putExtra(EXTRA_EXIT_TARGET, exitTargetToken)
    }

    private val pagerViewModel: MediaPagerViewModel by viewModels()
    private val sharedViewModel: SharedMediaFileViewModel by viewModels()
    private lateinit var exportController: ViewerExportController
    private lateinit var binding: ActivityMediaPagerBinding
    private lateinit var adapter: MediaPagerAdapter
    private lateinit var config: ViewerConfig
    private var pendingDelete: VaultFile? = null
    private var chromeVisible = true
    private var activePage: ViewerPageFragment? = null
    private var submittingItems = false
    private var windowSeeThrough = false
    private val exitTarget: ViewerExitTarget?
        get() = ViewerExitTargets.find(intent.getStringExtra(EXTRA_EXIT_TARGET))
    override val actionsEnabled: Boolean get() = config.actionsEnabled
    override val isChromeVisible: Boolean get() = chromeVisible
    private val hasOverlay: Boolean get() = supportFragmentManager.backStackEntryCount > 0

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Follow device rotation (and its auto-rotate setting) instead of BaseActivity's phone portrait lock.
        isManualOrientation = true
        val unlocked = MyApplication.getMainKeyHolder().exists()
        // Do not recreate viewer/edit fragments from saved state before unlocking.
        super.onCreate(if (unlocked) savedInstanceState else null)
        window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        if (!unlocked) {
            launchFullAppUnlock(this)
            return
        }
        binding = ActivityMediaPagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val source = intent.getSerializableExtra(EXTRA_SOURCE) as? ViewerSource ?: run {
            finish()
            return
        }
        config = intent.getSerializableExtra(EXTRA_CONFIG) as? ViewerConfig ?: ViewerConfig()
        chromeVisible = savedInstanceState?.getBoolean("chrome_visible", true) ?: true

        exportController = initContracts(sharedViewModel)
        applyEdgeToEdgeDarkBackground(binding.root)
        applyToolbarUnderStatusBar()
        setupPager()
        setupToolbar()
        observePager()
        observeActions()
        supportFragmentManager.addOnBackStackChangedListener(::updateOverlay)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (hasOverlay) supportFragmentManager.popBackStackImmediate() else finish()
            }
        })
        setChromeVisible(chromeVisible)
        pagerViewModel.load(source, config, intent.getStringExtra(EXTRA_START_FILE_ID))
        updateOverlay()
    }

    private fun applyToolbarUnderStatusBar() {
        val toolbarHeight = binding.toolbar.layoutParams.height
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            // Cutout too: in landscape the camera notch sits on a side edge.
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            with(binding.toolbar) {
                setPadding(paddingLeft, bars.top, paddingRight, paddingBottom)
                layoutParams = layoutParams.apply { height = toolbarHeight + bars.top }
            }
            insets
        }
    }

    private fun setupPager() {
        adapter = MediaPagerAdapter(this, pagerViewModel::stableIdOf)
        with(binding.viewPager) {
            adapter = this@MediaPagerActivity.adapter
            offscreenPageLimit = 1
            (getChildAt(0) as? RecyclerView)?.overScrollMode = View.OVER_SCROLL_NEVER
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    if (!submittingItems) pagerViewModel.fileAt(position)
                        ?.let(::onCurrentFileChanged)
                }
            })
        }
        with(binding.swipeDismiss) {
            canStartDismiss = {
                !hasOverlay && binding.viewPager.scrollState == ViewPager2.SCROLL_STATE_IDLE &&
                        activePage?.canStartDismiss() != false
            }
            canStartPinchDismiss = {
                !hasOverlay && binding.viewPager.scrollState == ViewPager2.SCROLL_STATE_IDLE &&
                        activePage?.canStartPinchDismiss() != false
            }
            canStartEdgeSwipe = { deltaX ->
                !hasOverlay && binding.viewPager.scrollState == ViewPager2.SCROLL_STATE_IDLE &&
                        activePage?.canStartPaging() != false && adapter.itemCount > 0 &&
                        !binding.viewPager.canScrollHorizontally(if (deltaX > 0) -1 else 1)
            }
            onDismissProgress = ::onDismissProgress
            onDismiss = ::finish
            onPinchStateChanged = ::setWindowSeeThrough
            pinchExitBounds = ::pinchExitBounds
            onPinchDismiss = {
                val seeThrough = windowSeeThrough
                finish()
                if (seeThrough) overridePendingTransition(0, 0)
            }
        }
    }

    private fun setWindowSeeThrough(seeThrough: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || seeThrough == windowSeeThrough) return
        if (seeThrough) {
            if (exitTarget == null) return
            // A see-through window lets the portrait-locked screen behind dictate orientation,
            // flipping the display mid-pinch. In landscape, pinch just closes without it.
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            windowSeeThrough = setTranslucent(true)
            if (!windowSeeThrough) window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        } else {
            setTranslucent(false)
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            windowSeeThrough = false
        }
    }

    private fun pinchExitBounds(): SwipeDismissLayout.ExitBounds? {
        if (!windowSeeThrough) return null
        val fileId = currentFile()?.id ?: return null
        val destination = exitTarget?.exitBoundsOnScreen(fileId) ?: return null
        val pageView = activePage?.view?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val content = activePage?.displayedContentBounds()
            ?: RectF(0f, 0f, pageView.width.toFloat(), pageView.height.toFloat())
        val contentRect = Rect()
        content.round(contentRect)
        binding.viewPager.offsetDescendantRectToMyCoords(pageView, contentRect)
        return SwipeDismissLayout.ExitBounds(RectF(contentRect), destination)
    }

    override fun setThemeStyle() {
        super.setThemeStyle()
        theme.applyStyle(R.style.MediaPagerWindowOverlay, true)
    }

    private fun setupToolbar() {
        with(binding.toolbar) {
            configureAppBar()
            backClickListener = { onBackPressedDispatcher.onBackPressed() }
            if (!config.actionsEnabled) return
            inflateMenu(R.menu.photo_view_menu)
            menu.findItem(R.id.menu_item_more).setOnMenuItemClickListener {
                currentFile()?.let { file ->
                    showVaultActionsDialog(
                        file,
                        sharedViewModel,
                        { setChromeVisible(true) },
                        toolbar = this,
                        exportController = exportController,
                        parentId = config.editParentId
                    )
                }
                true
            }
            menu.findItem(R.id.menu_item_metadata).setOnMenuItemClickListener {
                currentFile()?.let(::showMetadata)
                true
            }
            menu.findItem(R.id.menu_item_edit).setOnMenuItemClickListener {
                currentFile()?.let { file ->
                    isVisible = false
                    addFragment(
                        VaultEditFragment.newInstance(file, false, config.editParentId),
                        R.id.container
                    )
                }
                true
            }
        }
    }

    private fun observePager() {
        pagerViewModel.items.observe(this) { files ->
            submittingItems = true
            adapter.submit(files)
            pagerViewModel.consumeStartPosition()?.let {
                binding.viewPager.setCurrentItem(it, false)
            }
            submittingItems = false
            currentFile()?.let(::onCurrentFileChanged)
        }
        pagerViewModel.closeViewer.observe(this) { finish() }
    }

    private fun observeActions() {
        with(sharedViewModel) {
            onMediaFileDeleteConfirmed.observe(this@MediaPagerActivity) { confirmation ->
                confirmDelete(confirmation.vaultFile, confirmation.showConfirmDelete)
            }
            onMediaFileDeleted.observe(this@MediaPagerActivity) { deleted ->
                val target = pendingDelete
                pendingDelete = null
                if (deleted && target != null) {
                    MyApplication.bus().post(MediaFileDeletedEvent())
                    pagerViewModel.onFileDeleted(target.id)
                }
            }
            onMediaFileRenamed.observe(this@MediaPagerActivity) { renamed ->
                pagerViewModel.onFileRenamed(renamed)
                MyApplication.bus().post(VaultFileRenameEvent())
            }
            error.observe(this@MediaPagerActivity) {
                pendingDelete = null
                DialogUtils.showBottomMessage(this@MediaPagerActivity, getString(it), true)
            }
            onMediaFileExportStatus.observe(this@MediaPagerActivity) { status ->
                binding.progressBar.isVisible = status == MediaFileExportStatus.EXPORT_START
                if (status == MediaFileExportStatus.EXPORT_PROGRESS) {
                    DialogUtils.showBottomMessage(
                        this@MediaPagerActivity,
                        resources.getQuantityString(R.plurals.gallery_toast_files_exported, 1, 1),
                        false
                    )
                }
            }
        }
        observeVerificationMetadataSave(sharedViewModel)
    }

    private fun confirmDelete(file: VaultFile, showConfirm: Boolean) {
        val delete = {
            pendingDelete = file
            sharedViewModel.deleteMediaFiles(file)
        }
        if (!showConfirm) {
            delete()
            return
        }
        BottomSheetUtils.showConfirmSheet(
            supportFragmentManager,
            getString(R.string.Vault_Warning_Title),
            getString(R.string.Vault_Confirm_delete_Description),
            getString(R.string.Vault_Delete_anyway),
            getString(R.string.action_cancel),
            object : BottomSheetUtils.ActionConfirmed {
                override fun accept(isConfirmed: Boolean) {
                    if (isConfirmed) delete()
                }
            }
        )
    }

    private fun onCurrentFileChanged(file: VaultFile) {
        val kind = ViewerPageKind.of(file)
        pagerViewModel.select(file.id)
        if (hasOverlay) return
        binding.toolbar.setStartTextTitle(file.displayName)
        binding.toolbar.menu.findItem(R.id.menu_item_more)?.isVisible = config.actionsEnabled
        binding.toolbar.menu.findItem(R.id.menu_item_metadata)?.isVisible = file.metadata != null
        binding.toolbar.menu.findItem(R.id.menu_item_edit)?.isVisible = kind == ViewerPageKind.PHOTO
    }

    private fun currentFile(): VaultFile? = pagerViewModel.fileAt(binding.viewPager.currentItem)

    private fun showMetadata(file: VaultFile) {
        startActivity(
            Intent(this, MetadataViewerActivity::class.java)
                .putExtra(Metadata.VIEW_METADATA, file)
                .apply {
                    config.editParentId?.let {
                        putExtra(
                            MetadataViewerActivity.PARENT_ID,
                            it
                        )
                    }
                }
        )
    }

    override fun toggleChrome() = setChromeVisible(!chromeVisible)

    override fun setChromeVisible(visible: Boolean) {
        if (hasOverlay) return
        chromeVisible = visible
        binding.toolbar.isVisible = visible
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        activePage?.onChromeVisibilityChanged(visible)
        ViewCompat.requestApplyInsets(binding.root)
    }

    override fun onPageActive(page: ViewerPageFragment) {
        activePage = page
        page.setPlaybackEnabled(!hasOverlay)
    }

    override fun onPageInactive(page: ViewerPageFragment) {
        if (activePage === page) activePage = null
    }

    private fun onDismissProgress(progress: Float) {
        val alpha = ((1f - progress.coerceIn(0f, 1f)) * 255).toInt()
        binding.root.setBackgroundColor(Color.argb(alpha, 0, 0, 0))
        // Keep its measured height stable while dragging the content.
        binding.toolbar.alpha = 1f - progress
    }

    override fun exportFile(file: VaultFile) {
        if (!actionsEnabled || file.type == VaultFile.Type.DIRECTORY) return
        BottomSheetUtils.showConfirmSheet(
            supportFragmentManager,
            getString(R.string.gallery_save_to_device_dialog_title),
            getString(R.string.gallery_save_to_device_dialog_expl),
            getString(R.string.action_save),
            getString(R.string.action_cancel),
            object : BottomSheetUtils.ActionConfirmed {
                override fun accept(isConfirmed: Boolean) {
                    if (isConfirmed) {
                        exportController.export(file)
                    }
                }
            }
        )
    }

    private fun updateOverlay() {
        val showing = hasOverlay
        binding.container.isVisible = showing
        binding.viewPager.isUserInputEnabled = !showing
        activePage?.setPlaybackEnabled(!showing)
        (binding.container.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin =
                if (showing && binding.toolbar.isVisible) binding.toolbar.layoutParams.height else 0
            binding.container.layoutParams = this
        }
        if (!showing) {
            currentFile()?.let(::onCurrentFileChanged)
            setChromeVisible(chromeVisible)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("chrome_visible", chromeVisible)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        if (::binding.isInitialized) {
            binding.root.isVisible = MyApplication.getMainKeyHolder().exists()
        }
        super.onStart()
    }
}
