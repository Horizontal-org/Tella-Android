package org.horizontal.tella.mobile.views.fragment.forms

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.horizontal.tella.mobile.util.crash.CrashReporterProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import org.horizontal.tella.mobile.MyApplication
import org.horizontal.tella.mobile.bus.SingleLiveEvent
import org.horizontal.tella.mobile.data.database.DataSource
import org.horizontal.tella.mobile.data.database.KeyDataSource
import org.horizontal.tella.mobile.data.repository.OpenRosaRepository
import org.horizontal.tella.mobile.domain.entity.collect.CollectForm
import org.horizontal.tella.mobile.domain.entity.collect.CollectFormInstance
import org.horizontal.tella.mobile.domain.entity.collect.CollectFormInstanceStatus
import org.horizontal.tella.mobile.domain.entity.collect.CollectServer
import org.horizontal.tella.mobile.domain.entity.collect.FormMediaFile
import org.horizontal.tella.mobile.domain.entity.collect.FormMediaFileStatus
import org.horizontal.tella.mobile.domain.entity.collect.FormPair
import org.horizontal.tella.mobile.domain.entity.collect.ListFormResult
import org.horizontal.tella.mobile.domain.exception.NoConnectivityException
import org.horizontal.tella.mobile.domain.repository.IOpenRosaRepository
import org.horizontal.tella.mobile.odk.FormController
import org.javarosa.core.model.FormDef
import org.javarosa.core.model.instance.InstanceInitializationFactory
import org.javarosa.core.reference.ReferenceManager
import org.javarosa.form.api.FormEntryController
import org.javarosa.form.api.FormEntryModel
import javax.inject.Inject

@HiltViewModel
class SharedFormsViewModel @Inject constructor(
    private val mApplication: Application
) : AndroidViewModel(mApplication) {
    var onCreateFormController = SingleLiveEvent<FormController>()
    var onGetBlankFormDefSuccess = SingleLiveEvent<FormPair>()
    var onInstanceFormDefSuccess = SingleLiveEvent<CollectFormInstance>()

    private var _collectFormInstance = SingleLiveEvent<CollectFormInstance?>()
    val collectFormInstance: LiveData<CollectFormInstance?> get() = _collectFormInstance
    var onBlankFormsListResult = MutableLiveData<ListFormResult>()
    var onError = SingleLiveEvent<Throwable?>()
    var onFormDefError = SingleLiveEvent<Throwable?>()
    var showBlankFormRefreshLoading = SingleLiveEvent<Boolean>()
    var onNoConnectionAvailable = SingleLiveEvent<Boolean>()
    var onBlankFormDefRemoved = SingleLiveEvent<Boolean?>()
    var onDownloadBlankFormDefStart = SingleLiveEvent<Boolean?>()
    var onUpdateBlankFormDefStart = SingleLiveEvent<Boolean>()
    var onUpdateBlankFormDefSuccess = SingleLiveEvent<Pair<CollectForm, FormDef?>>()
    var onDownloadBlankFormDefSuccess = SingleLiveEvent<CollectForm?>()
    var onToggleFavoriteSuccess = SingleLiveEvent<CollectForm?>()
    var onFormInstanceDeleteSuccess = SingleLiveEvent<Boolean>()
    var onCountCollectServersEnded = SingleLiveEvent<Long>()
    var onUserCancel = SingleLiveEvent<Boolean>()
    var onFormCacheCleared = SingleLiveEvent<Boolean>()
    var showFab = MutableLiveData<Boolean>()
    var onSubmittedFormInstanceListSuccess = MutableLiveData<List<CollectFormInstance>>()
    var onOutboxFormInstanceListSuccess = MutableLiveData<List<CollectFormInstance>>()
    var onDraftFormInstanceListSuccess = MutableLiveData<List<CollectFormInstance>>()
    var onFormInstanceListError = SingleLiveEvent<Throwable?>()

    private var keyDataSource: KeyDataSource = MyApplication.getKeyDataSource()
    private val disposables = CompositeDisposable()
    private var odkRepository: IOpenRosaRepository = OpenRosaRepository()


    fun createFormController(collectForm: CollectForm, formDef: FormDef) {
        try {
            val instance = CollectFormInstance()
            instance.serverId = collectForm.serverId
            instance.serverName = collectForm.serverName
            instance.username = collectForm.username
            instance.status = CollectFormInstanceStatus.UNKNOWN
            instance.formID = collectForm.form.formID
            instance.version = collectForm.form.version
            instance.formName = collectForm.form.name
            instance.instanceName = collectForm.form.name
            createFormControllerWithLanguage(instance, formDef)
        } catch (throwable: Throwable) {
            onError.postValue(throwable)
        }
    }

    fun createFormController(instance: CollectFormInstance) {
        createFormControllerWithLanguage(instance, instance.formDef)
    }

    fun saveFormLanguage(formId: String, language: String) {
        disposables.add(
            keyDataSource.dataSource
                .firstElement()
                .flatMapCompletable { dataSource: DataSource ->
                    dataSource.setCollectFormLanguage(formId, language)
                }
                .subscribe({}, { throwable: Throwable? ->
                    CrashReporterProvider.get().recordException(throwable!!)
                })
        )
    }

    private fun createFormControllerWithLanguage(instance: CollectFormInstance, formDef: FormDef?) {
        val formId = instance.formID
        if (instance.formLanguage != null || formId == null) {
            postFormController(instance, formDef, instance.formLanguage)
            return
        }
        disposables.add(
            keyDataSource.dataSource
                .firstElement()
                .flatMap { dataSource: DataSource -> dataSource.getCollectFormLanguage(formId) }
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { language -> postFormController(instance, formDef, language) },
                    { postFormController(instance, formDef, null) },
                    { postFormController(instance, formDef, null) }
                )
        )
    }

    private fun postFormController(
        instance: CollectFormInstance, formDef: FormDef?, language: String?
    ) {
        try {
            onCreateFormController.postValue(createFormController(instance, formDef, language))
        } catch (throwable: Throwable) {
            onError.postValue(throwable)
        }
    }

    private fun createFormController(
        instance: CollectFormInstance, formDef: FormDef?, formLanguage: String?
    ): FormController {
        requireNotNull(formDef)
        val fem = FormEntryModel(formDef)
        val fec = FormEntryController(fem)
        val fc = FormController(fec, instance)
        FormController.setActive(fc)

        // true - no saved instance data..
        formDef.initialize(true, InstanceInitializationFactory())

        fc.applyPreferredLanguage(formLanguage)
        instance.formLanguage = fc.language

        // Remove previous forms
        // ReferenceManager.`__`().clearSession()
        ReferenceManager.instance().clearSession()
        fc.initFormChangeTracking() // set clear form to track changes
        return fc
    }

    fun getBlankFormDef(form: CollectForm?) {
        keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread()).flatMap { dataSource: DataSource ->
                dataSource.getBlankFormDef(form).toObservable()
            }?.subscribe({ formDef: FormDef? ->
                if (form != null && formDef != null) {
                    onGetBlankFormDefSuccess.postValue(FormPair(form, formDef))
                }
            }, { throwable: Throwable? ->
                CrashReporterProvider.get().recordException(throwable!!)
                onFormDefError.postValue(throwable)
            })?.let {
                disposables.add(
                    it
                )
            }
    }

    fun getInstanceFormDef(instanceId: Long) {
        disposables.add(keyDataSource.dataSource.flatMapSingle { dataSource: DataSource ->
                dataSource.getInstance(instanceId)
            }.flatMap { instance: CollectFormInstance ->
                MyApplication.keyRxVault.rxVault.firstOrError().flatMapObservable { rxVault ->
                        rxVault[instance.widgetMediaFilesIds].toObservable().map { vaultFiles ->
                                instance to vaultFiles
                            }
                    }
            }.subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .subscribe({ (instance, vaultFiles) ->
                // Process vault files
                vaultFiles.forEach { file ->
                    instance.setWidgetMediaFile(
                        file.name, FormMediaFile.fromMediaFile(file)
                    )
                }
                // Post success value
                onInstanceFormDefSuccess.postValue(maybeCloneInstance(instance))
            }, { throwable ->
                // Error handling
                CrashReporterProvider.get().recordException(throwable)
                onFormDefError.postValue(throwable)
            }))
    }

    private fun maybeCloneInstance(instance: CollectFormInstance): CollectFormInstance {
        if (instance.status == CollectFormInstanceStatus.SUBMITTED) {
            instance.clonedId = instance.id // we are clone of submitted form
            instance.id = 0
            instance.status = CollectFormInstanceStatus.UNKNOWN
            instance.updated = 0
            instance.instanceName = instance.formName
            for (mediaFile in instance.widgetMediaFiles) {
                mediaFile.status = FormMediaFileStatus.UNKNOWN
            }
        }
        return instance
    }

    fun toggleFavorite(collectForm: CollectForm?) {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread()).flatMapSingle { dataSource: DataSource ->
                dataSource.toggleFavorite(collectForm)
            }.subscribe({ updatedForm: CollectForm? ->
                updatedForm?.let { form ->
                    onToggleFavoriteSuccess.postValue(form) // Notify UI
                }
            }) { throwable: Throwable ->
                CrashReporterProvider.get().recordException(throwable)
                onError.postValue(throwable)
            })
    }

    fun deleteFormInstance(id: Long) {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapCompletable { dataSource: DataSource ->
                dataSource.deleteInstance(
                    id
                )
            }.subscribe({ onFormInstanceDeleteSuccess.postValue(true) }) { throwable: Throwable ->
                CrashReporterProvider.get().recordException(throwable)
                onError.postValue(throwable)
            })
    }

    fun countCollectServers() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapSingle { obj: DataSource -> obj.countCollectServers() }.subscribe({ num: Long ->
                onCountCollectServersEnded.postValue(
                    num
                )
            }) { throwable: Throwable ->
                CrashReporterProvider.get().recordException(throwable)
                onError.postValue(throwable)
            })
    }

    fun refreshBlankForms() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .doOnSubscribe { showBlankFormRefreshLoading.postValue(true) }
            .flatMap { dataSource: DataSource ->
                dataSource.listCollectServers().toObservable()
            }.flatMap { servers: List<CollectServer> ->
                if (servers.isEmpty()) {
                    Single.just(ListFormResult()).toObservable()
                }
                if (!MyApplication.isConnectedToInternet(mApplication.baseContext)) {
                    throw NoConnectivityException()
                }
                val singles: MutableList<Single<ListFormResult>> = ArrayList()
                for (server in servers) {
                    singles.add(odkRepository.formList(server))
                }
                Single.zip(
                    singles
                ) { objects: Array<Any?> ->
                    val allResults = ListFormResult()
                    for (obj in objects) {
                        if (obj is ListFormResult) {
                            val forms = obj.forms
                            val errors = obj.errors
                            allResults.forms.addAll(forms)
                            allResults.errors.addAll(errors)
                        }
                    }
                    allResults
                }.toObservable()
            }.flatMap { listFormResult ->
                keyDataSource.dataSource.flatMap { dataSource: DataSource ->
                    dataSource.updateBlankForms(
                        listFormResult
                    ).toObservable()
                }
            }.doFinally { showBlankFormRefreshLoading.postValue(false) }
            .subscribe({ listFormResult: ListFormResult ->
                // log errors if any in result..
                for (error in listFormResult.errors) {
                    CrashReporterProvider.get().recordException(error.exception)
                }
                onBlankFormsListResult.postValue(listFormResult)
            }) { throwable: Throwable? ->
                if (throwable is NoConnectivityException) {
                    onNoConnectionAvailable.postValue(true)
                } else {
                    CrashReporterProvider.get().recordException(
                        throwable
                            ?: throw NullPointerException("Expression 'throwable' must not be null")
                    )
                    onError.postValue(throwable)
                }
            })
    }

    fun listBlankForms() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread()).flatMap { dataSource: DataSource ->
                dataSource.listBlankForms().toObservable()
            }.subscribe({ forms: List<CollectForm>? ->
                onBlankFormsListResult.postValue(
                    ListFormResult(forms)
                )
            }) { throwable: Throwable? ->
                onError.postValue(
                    throwable
                )
            })
    }

    fun removeBlankFormDef(form: CollectForm?) {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapCompletable { dataSource: DataSource ->
                dataSource.removeBlankFormDef(
                    form
                )
            }.subscribe({ onBlankFormDefRemoved.postValue(true) }) { throwable: Throwable? ->
                CrashReporterProvider.get().recordException(
                    throwable
                        ?: throw NullPointerException("Expression 'throwable' must not be null")
                )
                onError.postValue(throwable)
            })
    }

    fun downloadBlankFormDef(form: CollectForm) {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .doOnSubscribe { onDownloadBlankFormDefStart.postValue(true) }
            .flatMap { dataSource: DataSource ->
                dataSource.getCollectServer(
                    form.serverId
                ).toObservable()
            }.flatMap { server: CollectServer? ->
                odkRepository.getFormDef(
                    server, form
                ).toObservable()
            }.flatMap { formDef: FormDef? ->
                keyDataSource.dataSource.flatMap { dataSource: DataSource ->
                    dataSource.updateBlankFormDef(
                        form, formDef
                    ).toObservable()
                }
            }.subscribe({
                onDownloadBlankFormDefStart.postValue(false)
                onDownloadBlankFormDefSuccess.postValue(
                    form
                )
            }) { throwable: Throwable? ->
                CrashReporterProvider.get().recordException(
                    throwable
                        ?: throw NullPointerException("Expression 'throwable' must not be null")
                )
                onFormDefError.postValue(throwable)
            })
    }

    fun updateBlankFormDef(form: CollectForm) {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .doOnSubscribe { onUpdateBlankFormDefStart.postValue(true) }
            .flatMap { dataSource: DataSource ->
                dataSource.getCollectServer(
                    form.serverId
                ).toObservable()
            }.flatMap { server: CollectServer? ->
                odkRepository.getFormDef(
                    server, form
                ).toObservable()
            }.flatMap { formDef: FormDef? ->
                keyDataSource.dataSource.flatMap { dataSource: DataSource ->
                    dataSource.updateBlankCollectFormDef(
                        form, formDef
                    ).toObservable()
                }
            }.doFinally { onUpdateBlankFormDefStart.postValue(false) }
            .subscribe({ formDef: FormDef? ->
                onUpdateBlankFormDefSuccess.postValue(
                    Pair(
                        form, formDef
                    )
                )
            }) { throwable: Throwable? ->
                CrashReporterProvider.get().recordException(throwable!!)
                onFormDefError.postValue(throwable)
            })
    }

    fun listDraftFormInstances() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapSingle { obj: DataSource -> obj.listDraftForms() }
            .subscribe({ forms: List<CollectFormInstance> ->
                onDraftFormInstanceListSuccess.postValue(forms)
            }, { throwable: Throwable? ->
                onFormInstanceListError.postValue(
                    throwable!!
                )
            }))
    }

    fun listSubmitFormInstances() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapSingle { obj: DataSource -> obj.listSentForms() }
            .subscribe({ forms: List<CollectFormInstance> ->
                onSubmittedFormInstanceListSuccess.postValue(
                    forms
                )
            }, { throwable: Throwable? ->
                onFormInstanceListError.postValue(
                    throwable
                )
            }))
    }

    fun listOutboxFormInstances() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapSingle { obj: DataSource -> obj.listPendingForms() }
            .subscribe({ forms: List<CollectFormInstance> ->
                onOutboxFormInstanceListSuccess.postValue(
                    forms
                )
            }, { throwable: Throwable? ->
                onFormInstanceListError.postValue(
                    throwable
                )
            }))
    }

    fun userCancel() {
        disposables.clear()
        onUserCancel.postValue(true)
    }

    fun deleteCachedForms() {
        disposables.add(keyDataSource.dataSource.subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapCompletable { dataSource: DataSource ->
                dataSource.removeCachedForms()
            }.subscribe({ onFormCacheCleared.postValue(true) }) { throwable: Throwable? ->
                CrashReporterProvider.get().recordException(
                    throwable
                        ?: throw NullPointerException("Expression 'throwable' must not be null")
                )
                onError.postValue(throwable)
            })
    }

    fun getFormInstance(instanceId: Long) {
        disposables.add(keyDataSource.dataSource.flatMapSingle { dataSource: DataSource ->
                dataSource.getInstance(instanceId)
            }.flatMap { instance: CollectFormInstance ->
                // Convert the Single to Observable
                MyApplication.keyRxVault.rxVault.firstOrError()
                    .flatMapObservable { rxVault ->  // Use flatMapObservable instead
                        rxVault[instance.widgetMediaFilesIds].toObservable()  // Convert List to Observable
                            .map { vaultFiles ->
                                instance to vaultFiles
                            }
                    }
            }.subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .subscribe({ (instance, vaultFiles) ->
                instance.setCollectInstanceAttachments(vaultFiles)
                _collectFormInstance.postValue(instance)
            }, { throwable ->
                CrashReporterProvider.get().recordException(throwable)
                onError.postValue(throwable)
            })
        )
    }
}