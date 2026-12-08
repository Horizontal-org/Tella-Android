package org.horizontal.tella.mobile.odk

import java.util.Locale

object OdkLanguages {
    private val LABEL_WITH_CODE = Regex("^(.*\\S)\\s*\\(([^()]+)\\)\\s*$")

    @JvmStatic
    fun splitLabel(label: String): Pair<String, String> {
        val match = LABEL_WITH_CODE.find(label) ?: return label.trim() to ""
        return match.groupValues[1] to match.groupValues[2].trim()
    }

    @JvmStatic
    fun key(label: String): String {
        val (name, code) = splitLabel(label)
        return (code.ifEmpty { name }).lowercase(Locale.ROOT)
    }

    @JvmStatic
    @JvmOverloads
    fun displayNames(label: String, appLocale: Locale = Locale.getDefault()): Pair<String, String> {
        val (name, code) = splitLabel(label)
        val codeLocale = localeFromCode(code)
        val languageFromName = languagesByName[name.lowercase(Locale.ROOT)]

        if (languageFromName != null && codeLocale?.language != languageFromName.language) {
            val qualifier = if (code.isEmpty()) "" else " ($code)"
            return nameOf(languageFromName, languageFromName) + qualifier to
                nameOf(languageFromName, appLocale) + qualifier
        }
        if (codeLocale == null) return label.trim() to ""
        return nameOf(codeLocale, codeLocale) to nameOf(codeLocale, appLocale)
    }

    private val languagesByName: Map<String, Locale> by lazy {
        val names = HashMap<String, Locale>()
        Locale.getISOLanguages().map { Locale(it) }.filter { isKnown(it) }.forEach { locale ->
            listOf(locale, Locale.ENGLISH).forEach { displayLocale ->
                val name = locale.getDisplayLanguage(displayLocale).lowercase(Locale.ROOT)
                if (!names.containsKey(name)) names[name] = locale
            }
        }
        names
    }

    private fun localeFromCode(code: String): Locale? =
        Locale.forLanguageTag(code.replace('_', '-')).takeIf { isKnown(it) }

    private fun isKnown(locale: Locale): Boolean {
        val english = locale.getDisplayLanguage(Locale.ENGLISH)
        return english.isNotEmpty() && !english.equals(locale.language, ignoreCase = true)
    }

    private fun nameOf(locale: Locale, displayLocale: Locale): String =
        locale.getDisplayName(displayLocale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(displayLocale) else it.toString() }

    @JvmStatic
    fun findLanguage(formLanguages: Array<String>?, languageKey: String?): String? {
        if (formLanguages == null || languageKey == null) return null
        return formLanguages.firstOrNull { key(it) == languageKey }
    }
}
