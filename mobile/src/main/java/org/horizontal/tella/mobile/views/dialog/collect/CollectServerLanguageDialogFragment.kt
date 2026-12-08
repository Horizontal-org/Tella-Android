package org.horizontal.tella.mobile.views.dialog.collect

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.data.sharedpref.Preferences
import org.horizontal.tella.mobile.databinding.DialogUwaziServerLanguageBinding
import org.horizontal.tella.mobile.domain.entity.collect.CollectServer
import org.horizontal.tella.mobile.views.adapters.uwazi.LanguageSelectorAdapter
import org.horizontal.tella.mobile.views.adapters.uwazi.ViewLanguageItem

class CollectServerLanguageDialogFragment : AppCompatDialogFragment() {

    private lateinit var binding: DialogUwaziServerLanguageBinding
    private val viewModel: CollectServerLanguageViewModel by viewModels()
    private val languageSelectorAdapter by lazy { LanguageSelectorAdapter() }
    private lateinit var server: CollectServer
    private var selectedKey: String? = null
    private var formIds: List<String> = emptyList()

    companion object {
        val TAG: String = CollectServerLanguageDialogFragment::class.java.simpleName
        private const val SERVER_KEY = "collect_server"

        @JvmStatic
        fun newInstance(server: CollectServer) = CollectServerLanguageDialogFragment().apply {
            arguments = bundleOf(SERVER_KEY to server)
        }

        @JvmStatic
        fun show(fragmentManager: FragmentManager, server: CollectServer) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            newInstance(server).show(fragmentManager, TAG)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = DialogUwaziServerLanguageBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = Dialog(requireActivity())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.apply {
            setBackgroundDrawable(
                ContextCompat.getDrawable(requireContext(), R.drawable.collect_server_dialog_layout_background)
            )
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        return dialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setWindowAnimations(R.style.CollectDialogAnimation)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        @Suppress("DEPRECATION")
        server = requireArguments().getSerializable(SERVER_KEY) as CollectServer

        with(binding) {
            tvDescription.setText(R.string.collect_server_language_expl)
            tvDescription.isVisible = false
            actions.isVisible = false
            actionsDivider.isVisible = false
            languageRecyclerView.layoutManager = LinearLayoutManager(requireContext())
            languageRecyclerView.adapter = languageSelectorAdapter
            toolbar.backClickListener = { dismiss() }
            backBtn.setOnClickListener { dismiss() }
            nextBtn.setOnClickListener { saveLanguage() }
        }

        viewModel.progress.observe(viewLifecycleOwner) { binding.progressCircular.isVisible = it }
        viewModel.languages.observe(viewLifecycleOwner) { result ->
            if (result.languages.size < 2) {
                dismiss()
                return@observe
            }
            formIds = result.formIds
            showLanguages(result.languages)
        }
        viewModel.loadLanguages(server)
    }

    private fun showLanguages(languages: List<CollectServerLanguage>) {
        val current = Preferences.getCollectServerLanguage(server.id)
        val items = languages.map { language ->
            ViewLanguageItem(
                languageSmallText = language.appLanguageName,
                languageBigText = language.nativeName,
                key = language.key,
                default = language.key == current,
                onLanguageClicked = { selectedKey = language.key }
            )
        }
        languageSelectorAdapter.setLanguages(
            items,
            languages.indexOfFirst { it.key == current }.coerceAtLeast(0)
        )
        with(binding) {
            tvDescription.isVisible = true
            actions.isVisible = true
            actionsDivider.isVisible = true
        }
    }

    private fun saveLanguage() {
        selectedKey?.takeIf { it != Preferences.getCollectServerLanguage(server.id) }?.let { key ->
            Preferences.setCollectServerLanguage(server.id, key)
            formIds.forEach { Preferences.removeCollectFormLanguage(it) }
        }
        dismiss()
    }
}
