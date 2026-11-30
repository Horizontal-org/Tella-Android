package org.horizontal.tella.mobile.views.activity.viewer

import android.app.Activity
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.MyApplication
import org.horizontal.tella.mobile.views.base_ui.BaseActivity
import org.horizontal.tella.mobile.views.fragment.vault.attachements.helpers.AttachmentsSheetHelper

/** One export session per Activity. No toolbar, file, launcher or Activity is stored globally. */
class ViewerExportController(
    private val activity: BaseActivity,
    private val viewModel: SharedMediaFileViewModel
) : DefaultLifecycleObserver {
    private var pendingFile: VaultFile? = null
    private var includeMetadata = false
    private var destroyed = false

    private val filePicker = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val file = pendingFile
        val withMetadata = includeMetadata
        clearPending()
        val destination = result.data?.data
        if (!destroyed && !activity.isFinishing && file != null && destination != null &&
            result.resultCode == Activity.RESULT_OK && MyApplication.getMainKeyHolder().exists()
        ) {
            viewModel.exportNewMediaFile(withMetadata, file, destination)
        }
    }

    init {
        activity.lifecycle.addObserver(this)
    }

    fun export(file: VaultFile) {
        if (destroyed || activity.isFinishing || pendingFile != null ||
            file.type == VaultFile.Type.DIRECTORY
        ) return
        if (file.metadata != null) {
            AttachmentsSheetHelper.showIncludeVerificationDialog(
                activity.supportFragmentManager, activity
            ) { withMetadata -> chooseDestination(file, withMetadata) }
        } else {
            chooseDestination(file, false)
        }
    }

    private fun chooseDestination(file: VaultFile, withMetadata: Boolean) {
        if (destroyed || activity.isFinishing) return
        activity.maybeChangeTemporaryTimeout {
            if (!destroyed && !activity.isFinishing && MyApplication.getMainKeyHolder().exists()) {
                pendingFile = file
                includeMetadata = withMetadata
                try {
                    filePicker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    })
                } catch (error: RuntimeException) {
                    clearPending()
                    throw error
                }
            }
        }
    }

    private fun clearPending() {
        pendingFile = null
        includeMetadata = false
    }

    override fun onDestroy(owner: LifecycleOwner) {
        destroyed = true
        clearPending()
        filePicker.unregister()
        owner.lifecycle.removeObserver(this)
    }
}
