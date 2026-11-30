package org.horizontal.tella.mobile.views.activity.viewer

import org.horizontal.tella.mobile.views.base_ui.BaseActivity

object PermissionsActionsHelper {
    /** Register before STARTED, and keep the returned controller on this Activity. */
    fun BaseActivity.initContracts(viewModel: SharedMediaFileViewModel): ViewerExportController =
        ViewerExportController(this, viewModel)
}
