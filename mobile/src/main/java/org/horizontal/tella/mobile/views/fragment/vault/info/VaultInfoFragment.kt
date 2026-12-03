package org.horizontal.tella.mobile.views.fragment.vault.info

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import com.hzontal.tella_vault.VaultFile
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.databinding.FragmentVaultInfoBinding
import org.horizontal.tella.mobile.util.DateUtil
import org.horizontal.tella.mobile.util.FileUtil
import org.horizontal.tella.mobile.util.VaultFolderPath
import org.horizontal.tella.mobile.views.activity.viewer.VerificationFileResolution
import org.horizontal.tella.mobile.views.base_ui.BaseBindingFragment
import org.horizontal.tella.mobile.views.fragment.vault.attachements.helpers.VAULT_FILE_ARG

class VaultInfoFragment : BaseBindingFragment<FragmentVaultInfoBinding>(FragmentVaultInfoBinding::inflate) {

    private val disposables = CompositeDisposable()

    companion object {
        const val VAULT_FILE_INFO_TOOLBAR = "VAULT_FILE_INFO_TOOLBAR"
        @JvmStatic
        fun newInstance(vaultFile: VaultFile, showToolbar: Boolean): VaultInfoFragment {
            val args = Bundle()
            args.putSerializable(VAULT_FILE_ARG, vaultFile)
            args.putBoolean(VAULT_FILE_INFO_TOOLBAR, showToolbar)
            val fragment = VaultInfoFragment()
            fragment.arguments = args
            return fragment
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initView()
    }

    private fun initView() {
        binding.toolbar.backClickListener = { back() }
        arguments?.getSerializable(VAULT_FILE_ARG)?.let {
            val vaultFile = it as VaultFile
            vaultFile.run {
                binding.run {
                    fileInfoTv.text = name
                    fileFormatTv.text = mimeType
                    fileCreatedTv.text = DateUtil.getDate(created)
                    fileSizeTv.text = FileUtil.getFileSizeString(size)
                    val notAvailable = getString(R.string.verification_info_field_metadata_not_available)
                    fileResolutionTv.text = notAvailable
                    fileLengthTv.text = notAvailable
                }
                bindFolderPath(id)
            }
            bindResolution(vaultFile)
        }
        val isToolbarShown = arguments?.getBoolean(VAULT_FILE_INFO_TOOLBAR) ?: false
        binding.toolbar.isVisible = isToolbarShown
        binding.appbar.isVisible = isToolbarShown
    }

    private fun bindResolution(file: VaultFile) {
        val notAvailable = getString(R.string.verification_info_field_metadata_not_available)
        disposables.add(
            Single.fromCallable { VerificationFileResolution.read(file) ?: notAvailable }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { resolution ->
                        if (isAdded) binding.fileResolutionTv.text = resolution
                    },
                    {
                        if (isAdded) binding.fileResolutionTv.text = notAvailable
                    }
                )
        )
    }

    override fun onDestroyView() {
        disposables.clear()
        super.onDestroyView()
    }

    private fun bindFolderPath(fileId: String?) {
        disposables.add(
            VaultFolderPath.resolveAsync(fileId)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { path ->
                        if (isAdded) {
                            binding.filePathTv.text = path
                        }
                    },
                    {
                        if (isAdded) {
                            binding.filePathTv.text = VaultFolderPath.ROOT
                        }
                    }
                )
        )
    }
}
