package org.horizontal.tella.mobile.views.activity.viewer.pager

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.DiffUtil
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.InfoPageFragment
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.AudioPageFragment
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.PdfPageFragment
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.PhotoPageFragment
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.VideoPageFragment
import org.horizontal.tella.mobile.views.activity.viewer.pager.pages.withFileId

class MediaPagerAdapter(
    activity: FragmentActivity,
    private val stableIdOf: (String) -> Long
) : FragmentStateAdapter(activity) {

    private var items: List<VaultFile> = emptyList()
    private var itemIds: Set<Long> = emptySet()

    fun submit(newItems: List<VaultFile>) {
        val old = items
        items = newItems
        itemIds = newItems.mapTo(HashSet(newItems.size)) { stableIdOf(it.id) }
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = newItems.size
            override fun areItemsTheSame(o: Int, n: Int) = old[o].id == newItems[n].id
            override fun areContentsTheSame(o: Int, n: Int) = old[o].name == newItems[n].name
        }).dispatchUpdatesTo(this)
    }

    override fun getItemCount() = items.size

    override fun getItemId(position: Int): Long = stableIdOf(items[position].id)

    override fun containsItem(itemId: Long): Boolean = itemId in itemIds

    override fun createFragment(position: Int): Fragment {
        val file = items[position]
        val page = when (ViewerPageKind.of(file)) {
            ViewerPageKind.PHOTO -> PhotoPageFragment()
            ViewerPageKind.VIDEO -> VideoPageFragment()
            ViewerPageKind.AUDIO -> AudioPageFragment()
            ViewerPageKind.PDF -> PdfPageFragment()
            ViewerPageKind.FOLDER,
            ViewerPageKind.UNSUPPORTED -> InfoPageFragment()
        }
        return page.withFileId(file.id)
    }
}
