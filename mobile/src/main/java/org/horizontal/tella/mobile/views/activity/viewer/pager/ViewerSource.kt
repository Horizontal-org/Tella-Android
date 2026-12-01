package org.horizontal.tella.mobile.views.activity.viewer.pager

import com.hzontal.tella_vault.VaultFile
import com.hzontal.tella_vault.filter.FilterType
import com.hzontal.tella_vault.filter.Sort
import com.hzontal.utils.MediaFile
import java.io.Serializable

sealed interface ViewerSource : Serializable {

    data class VaultFolder(
        val parentId: String?,
        val filterType: FilterType,
        val sortType: Sort.Type,
        val sortDirection: Sort.Direction
    ) : ViewerSource {
        fun toSort() = Sort().apply {
            type = sortType
            direction = sortDirection
        }
    }

    data class FileIds(val ids: List<String>) : ViewerSource
}

data class ViewerConfig(
    val actionsEnabled: Boolean = true,
    val includeFolders: Boolean = true,
    val editParentId: String? = null
) : Serializable

enum class ViewerPageKind(val supportsLandscape: Boolean) {
    PHOTO(true),
    VIDEO(true),
    AUDIO(false),
    PDF(false),
    FOLDER(false),
    UNSUPPORTED(false);

    companion object {
        fun of(file: VaultFile): ViewerPageKind {
            if (file.type == VaultFile.Type.DIRECTORY) return FOLDER
            if (MediaFile.isPDFFile(file.name, file.mimeType)) return PDF
            val mime = file.mimeType ?: return UNSUPPORTED
            return when {
                MediaFile.isImageFileType(mime) -> PHOTO
                MediaFile.isVideoFileType(mime) -> VIDEO
                MediaFile.isAudioFileType(mime) -> AUDIO
                else -> UNSUPPORTED
            }
        }
    }
}

val VaultFile.displayName: String
    get() = if (type == VaultFile.Type.DIRECTORY) name.orEmpty().replaceFirstChar { it.titlecase() } else name.orEmpty()
