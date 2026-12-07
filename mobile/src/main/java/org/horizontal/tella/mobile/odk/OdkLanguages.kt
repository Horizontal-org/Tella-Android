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
    fun displayNames(label: String): Pair<String, String> {
        val (name, code) = splitLabel(label)
        val locale = code.takeIf { it.isNotEmpty() }?.let { Locale.forLanguageTag(it.replace('_', '-')) }
        val english = locale?.getDisplayLanguage(Locale.ENGLISH)
        if (locale == null || english.isNullOrEmpty() || english.equals(locale.language, ignoreCase = true)) {
            return name to name
        }
        val native = locale.getDisplayLanguage(locale).ifEmpty { english }
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        return native to english
    }

    @JvmStatic
    fun findLanguage(formLanguages: Array<String>?, languageKey: String?): String? {
        if (formLanguages == null || languageKey == null) return null
        return formLanguages.firstOrNull { key(it) == languageKey }
    }
}
