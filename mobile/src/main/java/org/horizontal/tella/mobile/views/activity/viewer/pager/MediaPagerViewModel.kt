package org.horizontal.tella.mobile.views.activity.viewer.pager

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.recyclerview.widget.RecyclerView
import com.hzontal.tella_vault.VaultFile
import com.hzontal.tella_vault.rx.RxVault
import dagger.hilt.android.lifecycle.HiltViewModel
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import org.horizontal.tella.mobile.MyApplication
import org.horizontal.tella.mobile.bus.SingleLiveEvent
import org.horizontal.tella.mobile.util.crash.CrashReporterProvider
import javax.inject.Inject

@HiltViewModel
class MediaPagerViewModel @Inject constructor(private val savedState: SavedStateHandle) : ViewModel() {

    private val disposables = CompositeDisposable()

    private val _items = MutableLiveData<List<VaultFile>>(emptyList())
    val items: LiveData<List<VaultFile>> = _items

    private val _closeViewer = SingleLiveEvent<Unit>()
    val closeViewer: LiveData<Unit> = _closeViewer

    private var pendingStartPosition: Int? = null
    private var loaded = false

    fun load(source: ViewerSource, config: ViewerConfig, startFileId: String?) {
        if (loaded) return
        loaded = true
        disposables.add(
            MyApplication.keyRxVault.rxVault
                .firstOrError()
                .flatMap { rxVault ->
                    query(rxVault, source)
                        .map { files ->
                            files.filter { config.includeFolders || it.type != VaultFile.Type.DIRECTORY }
                        }
                        .flatMap { files -> withFolderSizes(rxVault, files) }
                }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { files ->
                        acceptFiles(files, startFileId)
                    },
                    { throwable ->
                        CrashReporterProvider.get().recordException(throwable)
                        _closeViewer.value = Unit
                    }
                )
        )
    }

    internal fun acceptFiles(files: List<VaultFile>, startFileId: String?) {
        if (files.isEmpty()) {
            _closeViewer.value = Unit
            return
        }
        val selectedId = savedState.get<String>("selected_id") ?: startFileId
        pendingStartPosition = files.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
        _items.value = files
    }

    private fun query(rxVault: RxVault, source: ViewerSource): Single<List<VaultFile>> =
        when (source) {
            is ViewerSource.VaultFolder -> if (source.parentId == null) {
                rxVault.list(null, source.filterType, source.toSort(), null)
            } else {
                rxVault.get(source.parentId).flatMap { parent ->
                    rxVault.list(parent, source.filterType, source.toSort(), null)
                }
            }

            is ViewerSource.FileIds -> Observable.fromIterable(source.ids)
                .concatMapMaybe { id -> rxVault.get(id).toMaybe().onErrorComplete() }
                .toList()
                .map { it.toList() }
        }

    private fun withFolderSizes(rxVault: RxVault, files: List<VaultFile>): Single<List<VaultFile>> =
        Observable.fromIterable(files.filter { it.type == VaultFile.Type.DIRECTORY })
            .concatMapCompletable { folder ->
                folderSize(rxVault, folder).doOnSuccess { folder.size = it }.ignoreElement()
            }
            .toSingleDefault(files)

    private fun folderSize(rxVault: RxVault, folder: VaultFile): Single<Long> =
        rxVault.list(folder)
            .flattenAsObservable { it }
            .concatMapSingle { child ->
                if (child.type == VaultFile.Type.DIRECTORY) folderSize(rxVault, child) else Single.just(child.size)
            }
            .reduce(0L) { total, size -> total + size }

    fun consumeStartPosition(): Int? = pendingStartPosition.also { pendingStartPosition = null }

    fun fileAt(position: Int): VaultFile? = _items.value?.getOrNull(position)

    fun fileById(id: String?): VaultFile? = _items.value?.firstOrNull { it.id == id }

    fun stableIdOf(fileId: String): Long {
        var hash = FNV_OFFSET
        for (char in fileId) {
            hash = (hash xor char.code.toLong()) * FNV_PRIME
        }
        return if (hash == RecyclerView.NO_ID) 0L else hash
    }

    fun select(fileId: String) {
        savedState["selected_id"] = fileId
    }

    fun onFileDeleted(fileId: String) {
        val current = _items.value.orEmpty()
        val index = current.indexOfFirst { it.id == fileId }
        if (index < 0) return
        val remaining = current.filterIndexed { i, _ -> i != index }
        pendingStartPosition = index.takeIf { it < remaining.size }
        remaining.getOrNull(index)?.let { select(it.id) }
        _items.value = remaining
        if (remaining.isEmpty() || index >= remaining.size) {
            _closeViewer.value = Unit
            return
        }
    }

    fun onFileRenamed(renamed: VaultFile) {
        _items.value = _items.value?.map { current ->
            if (current.id != renamed.id) return@map current
            if (renamed.type == VaultFile.Type.DIRECTORY) renamed.size = current.size
            renamed
        }
    }

    override fun onCleared() {
        disposables.dispose()
        super.onCleared()
    }

    private companion object {
        const val FNV_OFFSET = -0x340d631b7bdddcdbL
        const val FNV_PRIME = 0x100000001b3L
    }
}
