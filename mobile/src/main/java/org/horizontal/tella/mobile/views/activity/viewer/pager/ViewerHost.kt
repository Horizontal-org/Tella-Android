package org.horizontal.tella.mobile.views.activity.viewer.pager

import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.ViewerPageFragment
import com.hzontal.tella_vault.VaultFile

interface ViewerHost {
    val actionsEnabled: Boolean
    val isChromeVisible: Boolean
    fun exportFile(file: VaultFile)
    fun toggleChrome()
    fun setChromeVisible(visible: Boolean)
    fun onPageActive(page: ViewerPageFragment)
    fun onPageInactive(page: ViewerPageFragment)
}
