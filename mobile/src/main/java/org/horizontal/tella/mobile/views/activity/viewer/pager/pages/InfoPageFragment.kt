package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.os.Bundle
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.databinding.FragmentViewerInfoBinding
import org.horizontal.tella.mobile.views.activity.viewer.pager.displayName
import org.horizontal.tella.mobile.views.fragment.vault.adapters.vaultDocumentIcon

class InfoPageFragment : ViewerPageFragment() {

    private var binding: FragmentViewerInfoBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = FragmentViewerInfoBinding.inflate(inflater, container, false).also {
        binding = it
        it.root.setOnClickListener { viewerHost.toggleChrome() }
        it.fileCard.fileAction.apply {
            setImageResource(R.drawable.ic_save_alt_24px)
            contentDescription = getString(R.string.gallery_action_desc_save_to_device)
            setOnClickListener { vaultFile?.let(viewerHost::exportFile) }
        }
    }.root

    override fun bind(file: VaultFile) {
        binding?.apply {
            val folder = file.type == VaultFile.Type.DIRECTORY
            fileCard.fileName.text = file.displayName
            fileCard.fileSize.text = Formatter.formatShortFileSize(requireContext(), file.size)
            fileCard.fileIcon.setImageResource(
                if (folder) R.drawable.ic_folder_24px else vaultDocumentIcon(
                    file.name,
                    file.mimeType
                )
            )
            fileCard.fileAction.isVisible = !folder && viewerHost.actionsEnabled
            unsupportedMessage.isVisible = !folder
        }
    }

    override fun release() {
        binding?.fileCard?.fileName?.text = null
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
