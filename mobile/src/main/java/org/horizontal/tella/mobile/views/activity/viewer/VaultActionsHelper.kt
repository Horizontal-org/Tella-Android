package org.horizontal.tella.mobile.views.activity.viewer

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.FragmentManager
import com.hzontal.tella_vault.Metadata
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.media.MediaFileHandler
import org.horizontal.tella.mobile.views.activity.MetadataViewerActivity
import org.horizontal.tella.mobile.views.base_ui.BaseActivity
import org.horizontal.tella.mobile.views.fragment.vault.attachements.helpers.AttachmentsSheetHelper
import org.horizontal.tella.mobile.views.fragment.vault.edit.VaultEditFragment
import org.horizontal.tella.mobile.views.fragment.vault.info.VaultInfoFragment
import org.hzontal.shared_ui.appbar.ToolbarComponent
import org.hzontal.shared_ui.bottomsheet.BottomSheetUtils
import org.hzontal.shared_ui.bottomsheet.VaultSheetUtils
import org.hzontal.shared_ui.bottomsheet.VaultSheetUtils.showVaultActionsSheet
import org.hzontal.shared_ui.utils.DialogUtils

/**
 * Helper object for handling Vault actions
 * The VaultActionsHelper is a utility class designed to handle actions related to a VaultFile,
 * which represents a file stored securely in a vault.
 */
object VaultActionsHelper {


    /**
     * Show the Vault actions dialog, which displays available actions for the given VaultFile.
     *
     * @param vaultFile The VaultFile for which actions will be displayed.
     * @param viewModel The SharedMediaFileViewModel for performing actions on the VaultFile.
     * @param unitFunction A lambda function representing an action to be executed.
     * @param toolbar The Toolbar associated with the current activity.
     */
    fun BaseActivity.showVaultActionsDialog(
        vaultFile: VaultFile,
        viewModel: SharedMediaFileViewModel,
        unitFunction: () -> Unit,
        toolbar: Toolbar,
        exportController: ViewerExportController,
        parentId: String? = null
    ) {


        // Create an instance of the VaultSheetUtils.IVaultActions interface to handle Vault actions
        val vaultActions = object : VaultSheetUtils.IVaultActions {
            // The following methods are placeholders for Vault actions and can be implemented as needed
            // Implement the methods for upload, share, move, rename, save, info, delete

            /**
             * Placeholder for the upload action.
             */
            override fun upload() {
            }

            /**
             * Trigger the share action, possibly with temporary timeout changes.
             */
            override fun share() {
                this@showVaultActionsDialog.maybeChangeTemporaryTimeout {
                    shareMediaFile(vaultFile)
                }
            }

            /**
             * Placeholder for the move action.
             */
            override fun move() {
            }

            /**
             * Rename the VaultFile using a VaultSheetUtils.showVaultRenameSheet dialog.
             */
            override fun rename() {
                VaultSheetUtils.showVaultRenameSheet(
                    supportFragmentManager,
                    getString(R.string.Vault_RenameFile_SheetTitle),
                    getString(R.string.action_cancel),
                    getString(R.string.action_ok), this@showVaultActionsDialog,
                    vaultFile.name
                ) { name: String? ->
                    name?.let { viewModel.run { renameVaultFile(vaultFile.id, it) } }
                }

            }

            /**
             * Show a confirmation dialog to save the VaultFile to the device.
             */
            override fun save() {
                BottomSheetUtils.showConfirmSheet(
                    supportFragmentManager,
                    getString(R.string.gallery_save_to_device_dialog_title),
                    getString(R.string.gallery_save_to_device_dialog_expl),
                    getString(R.string.action_save),
                    getString(R.string.action_cancel),
                    object : BottomSheetUtils.ActionConfirmed {
                        override fun accept(isConfirmed: Boolean) {
                            if (isConfirmed) {
                                exportController.export(vaultFile)
                            }
                        }
                    }
                )
            }

            /**
             * Show the information of the VaultFile using a VaultInfoFragment.
             */
            override fun info() {
                unitFunction()
                val infoTitle = getString(R.string.Vault_FileInfo)
                if (toolbar is ToolbarComponent) toolbar.setStartTextTitle(infoTitle) else toolbar.title = infoTitle
                toolbar.menu.findItem(R.id.menu_item_more).isVisible = false
                toolbar.menu.findItem(R.id.menu_item_metadata).isVisible = false
                toolbar.menu.findItem(R.id.menu_item_edit)?.isVisible = false
                invalidateOptionsMenu()
                addFragment(
                    vaultFile.let { VaultInfoFragment.newInstance(it, false) },
                    R.id.container
                )
            }

            /**
             * Edit the file of the VaultFile using a VaultEditFragment.
             */
            override fun edit() {
                unitFunction()
                toolbar.visibility = View.GONE
                addFragment(
                    vaultFile.let { VaultEditFragment.newInstance(it, false) },
                    R.id.container
                )
            }

            /**
             * Show a confirmation dialog to delete the VaultFile.
             */
            override fun delete() {
                BottomSheetUtils.showConfirmSheet(
                    supportFragmentManager,
                    getString(R.string.Vault_DeleteFile_SheetTitle),
                    getString(R.string.Vault_deleteFile_SheetDesc),
                    getString(R.string.action_delete),
                    getString(R.string.action_cancel),
                    object : BottomSheetUtils.ActionConfirmed {
                        override fun accept(isConfirmed: Boolean) {
                            if (isConfirmed) {
                                vaultFile.let { viewModel.confirmDeleteMediaFile(it) }
                            }
                        }
                    }
                )
            }

            override fun showVerificationInformation() {
                openVerificationInformation(this@showVaultActionsDialog, vaultFile, parentId)
            }

        }
        // Show the Vault actions dialog with available actions for the given VaultFile
        showVaultActionsSheet(
            supportFragmentManager,
            vaultFile.name,
            getString(R.string.Vault_Upload_SheetAction),
            getString(R.string.Vault_Share_SheetAction),
            getString(R.string.Vault_Move_SheetDesc),
            getString(R.string.Vault_Rename_SheetAction),
            getString(R.string.gallery_action_desc_save_to_device),
            getString(R.string.Vault_File_SheetAction),
            getString(R.string.Vault_Delete_SheetAction),
            getString(R.string.Vault_FileEdit_SheetAction),
            isDirectory = false,
            isMultipleFiles = false,
            isUploadVisible = false,
            isMoveVisible = false,
            isVerificationInfoVisible = vaultFile.metadata != null,
            verificationInfoLabel = getString(R.string.verification_info_app_bar),
            action = vaultActions
        )
    }

    fun BaseActivity.observeVerificationMetadataSave(viewModel: SharedMediaFileViewModel) {
        viewModel.verificationMetadataSaved.observe(this) { file ->
            DialogUtils.showBottomMessage(
                this,
                getString(R.string.verification_save_csv_vault_success, file.name),
                false
            )
        }
        viewModel.verificationMetadataAlreadySaved.observe(this) { path ->
            showVerificationCsvAlreadySavedSheet(supportFragmentManager, this, path)
        }
    }

    @JvmStatic
    fun openVerificationInformation(
        context: Context,
        vaultFile: VaultFile,
        parentId: String?
    ) {
        val intent = Intent(context, MetadataViewerActivity::class.java)
        intent.putExtra(Metadata.VIEW_METADATA, vaultFile)
        if (!parentId.isNullOrBlank()) {
            intent.putExtra(MetadataViewerActivity.PARENT_ID, parentId)
        }
        context.startActivity(intent)
    }

    @JvmStatic
    fun showVerificationCsvAlreadySavedSheet(
        fragmentManager: FragmentManager,
        context: Context,
        path: String
    ) {
        BottomSheetUtils.showStandardSheet(
            fragmentManager = fragmentManager,
            titleText = context.getString(R.string.verification_save_csv_already_saved_title),
            descriptionText = context.getString(R.string.verification_save_csv_already_saved_expl),
            actionButtonLabel = context.getString(R.string.verification_save_csv_already_saved_action),
            cancelButtonLabel = null,
            secondaryDescriptionText = context.getString(
                R.string.verification_save_csv_already_saved_path,
                path
            )
        )
    }

    private fun BaseActivity.shareMediaFile(vaultFile: VaultFile) {
        if (vaultFile.metadata != null) {
            AttachmentsSheetHelper.showShareFileWithMetadataDialog(vaultFile, this)
        } else {
            MediaFileHandler.startShareActivity(this, vaultFile, false)
        }
    }
}
