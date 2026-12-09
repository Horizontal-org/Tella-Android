package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.graphics.RectF
import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.MyApplication
import org.horizontal.tella.mobile.views.activity.viewer.pager.MediaPagerViewModel
import org.horizontal.tella.mobile.views.activity.viewer.pager.ViewerHost

abstract class ViewerPageFragment : Fragment() {
    companion object {
        const val ARG_FILE_ID = "file_id"
    }

    protected val pagerViewModel: MediaPagerViewModel by activityViewModels()
    protected val viewerHost: ViewerHost get() = requireActivity() as ViewerHost
    protected val vaultFile: VaultFile?
        get() = pagerViewModel.fileById(requireArguments().getString(ARG_FILE_ID))

    private var boundFile: VaultFile? = null
    private var playbackEnabled = true
    private var pageActive = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        pagerViewModel.items.observe(viewLifecycleOwner) {
            val file = vaultFile.takeIf { MyApplication.getMainKeyHolder().exists() }
            if (file == null) {
                deactivate()
                release()
                boundFile = null
            } else if (boundFile !== file) {
                boundFile = file
                bind(file)
                updateActiveState()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (boundFile == null && MyApplication.getMainKeyHolder().exists()) vaultFile?.let {
            boundFile = it
            bind(it)
        }
    }

    override fun onResume() {
        super.onResume()
        viewerHost.onPageActive(this)
        onChromeVisibilityChanged(viewerHost.isChromeVisible)
        updateActiveState()
    }

    override fun onPause() {
        deactivate()
        viewerHost.onPageInactive(this)
        super.onPause()
    }

    fun setPlaybackEnabled(enabled: Boolean) {
        playbackEnabled = enabled
        updateActiveState()
    }

    private fun updateActiveState() {
        if (isResumed && boundFile != null && playbackEnabled && MyApplication.getMainKeyHolder().exists()) {
            if (!pageActive) {
                pageActive = true
                onPageActive()
            }
        } else deactivate()
    }

    private fun deactivate() {
        if (pageActive) {
            pageActive = false
            onPageInactive()
        }
    }

    open fun canStartDismiss(): Boolean = true
    open fun canStartPaging(): Boolean = true
    open fun canStartPinchDismiss(): Boolean = canStartDismiss()
    open fun displayedContentBounds(): RectF? = null
    open fun onChromeVisibilityChanged(visible: Boolean) {}

    override fun onStop() {
        deactivate()
        release()
        boundFile = null
        super.onStop()
    }

    override fun onDestroyView() {
        deactivate()
        release()
        boundFile = null
        super.onDestroyView()
    }

    protected abstract fun bind(file: VaultFile)
    protected abstract fun release()
    protected open fun onPageActive() {}
    protected open fun onPageInactive() {}
}

fun <T : ViewerPageFragment> T.withFileId(fileId: String): T = apply {
    arguments = bundleOf(ViewerPageFragment.ARG_FILE_ID to fileId)
}
