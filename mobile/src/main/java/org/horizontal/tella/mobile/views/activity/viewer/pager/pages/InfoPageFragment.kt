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
        it.saveFile.setOnClickListener { vaultFile?.let(viewerHost::exportFile) }
    }.root

    override fun bind(file: VaultFile) {
        binding?.apply {
            val folder = file.type == VaultFile.Type.DIRECTORY
            fileName.text = file.name
            fileSize.text = Formatter.formatShortFileSize(requireContext(), file.size)
            fileIcon.setImageResource(
                if (folder) R.drawable.ic_folder_24px else vaultDocumentIcon(
                    file.name,
                    file.mimeType
                )
            )
            saveFile.isVisible = !folder && viewerHost.actionsEnabled
            unsupportedMessage.isVisible = !folder
        }
    }

    override fun release() {
        binding?.fileName?.text = null
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
