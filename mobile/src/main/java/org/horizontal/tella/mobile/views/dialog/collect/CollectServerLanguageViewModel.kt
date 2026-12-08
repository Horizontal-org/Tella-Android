package org.horizontal.tella.mobile.views.dialog.collect

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import org.horizontal.tella.mobile.data.repository.OpenRosaRepository
import org.horizontal.tella.mobile.domain.entity.collect.CollectServer
import org.horizontal.tella.mobile.domain.repository.IOpenRosaRepository
import org.horizontal.tella.mobile.odk.OdkLanguages
import org.horizontal.tella.mobile.util.crash.CrashReporterProvider

data class CollectServerLanguage(
    val key: String,
    val nativeName: String,
    val appLanguageName: String
)

data class CollectServerLanguages(
    val languages: List<CollectServerLanguage>,
    val formIds: List<String>
)

class CollectServerLanguageViewModel : ViewModel() {
    private val odkRepository: IOpenRosaRepository = OpenRosaRepository()
    private val disposables = CompositeDisposable()

    private val _languages = MutableLiveData<CollectServerLanguages>()
    val languages: LiveData<CollectServerLanguages> get() = _languages

    private val _progress = MutableLiveData<Boolean>()
    val progress: LiveData<Boolean> get() = _progress

    fun loadLanguages(server: CollectServer) {
        if (_languages.value != null || _progress.value == true) return

        disposables.add(
            odkRepository.formList(server)
                .toObservable()
                .flatMap { result ->
                    val forms = result.forms
                    Observable.fromIterable(forms)
                        .concatMap { form ->
                            odkRepository.getFormDef(server, form)
                                .map { formDef ->
                                    formDef.localizer?.availableLocales?.toList().orEmpty()
                                }
                                .onErrorReturnItem(emptyList())
                                .toObservable()
                        }
                        .toList()
                        .map { perForm ->
                            CollectServerLanguages(
                                languages = mergeLanguages(perForm.flatten()),
                                formIds = forms.mapNotNull { it.form?.formID }
                            )
                        }
                        .toObservable()
                }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doOnSubscribe { _progress.postValue(true) }
                .doFinally { _progress.postValue(false) }
                .subscribe({ _languages.value = it }, { throwable ->
                    CrashReporterProvider.get().recordException(throwable)
                    _languages.value = CollectServerLanguages(emptyList(), emptyList())
                })
        )
    }

    override fun onCleared() {
        disposables.dispose()
        super.onCleared()
    }

    companion object {
        @JvmStatic
        fun mergeLanguages(labels: List<String>): List<CollectServerLanguage> =
            labels.groupBy { OdkLanguages.key(it) }
                .map { (key, sameLanguage) ->
                    val (nativeName, appLanguageName) = OdkLanguages.displayNames(sameLanguage.first())
                    CollectServerLanguage(key, nativeName, appLanguageName)
                }
    }
}
