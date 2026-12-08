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
import androidx.recyclerview.widget.LinearLayoutManager
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.databinding.DialogUwaziServerLanguageBinding
import org.horizontal.tella.mobile.odk.OdkLanguages
import org.horizontal.tella.mobile.views.adapters.uwazi.LanguageSelectorAdapter
import org.horizontal.tella.mobile.views.adapters.uwazi.ViewLanguageItem

class CollectFormLanguageDialogFragment : AppCompatDialogFragment() {

    interface CollectFormLanguageDialogHandler {
        fun onFormLanguageSelected(language: String)
    }

    private lateinit var binding: DialogUwaziServerLanguageBinding
    private val languageSelectorAdapter by lazy { LanguageSelectorAdapter() }
    private var selectedLanguage: String? = null

    companion object {
        val TAG: String = CollectFormLanguageDialogFragment::class.java.simpleName
        private const val LANGUAGES_KEY = "languages"
        private const val SELECTED_KEY = "selected"

        @JvmStatic
        fun newInstance(languages: Array<String>, selected: String?) =
            CollectFormLanguageDialogFragment().apply {
                arguments = bundleOf(LANGUAGES_KEY to languages, SELECTED_KEY to selected)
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
        val languages = requireArguments().getStringArray(LANGUAGES_KEY).orEmpty()
        val current = requireArguments().getString(SELECTED_KEY)

        with(binding) {
            progressCircular.isVisible = false
            tvDescription.setText(R.string.collect_form_dialog_expl_change_language)
            languageRecyclerView.layoutManager = LinearLayoutManager(requireContext())
            languageRecyclerView.adapter = languageSelectorAdapter
            toolbar.backClickListener = { dismiss() }
            backBtn.setOnClickListener { dismiss() }
            nextBtn.setOnClickListener {
                val language = selectedLanguage
                dismiss()
                if (language != null && language != current) {
                    (activity as? CollectFormLanguageDialogHandler)?.onFormLanguageSelected(language)
                }
            }
        }

        val items = languages.map { language ->
            val (nativeName, appLanguageName) = OdkLanguages.displayNames(language)
            ViewLanguageItem(
                languageSmallText = appLanguageName,
                languageBigText = nativeName,
                key = language,
                default = language == current,
                onLanguageClicked = { selectedLanguage = language }
            )
        }
        languageSelectorAdapter.setLanguages(items, languages.indexOf(current).coerceAtLeast(0))
    }
}
