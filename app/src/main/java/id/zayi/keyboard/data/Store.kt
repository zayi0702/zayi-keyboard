package id.zayi.keyboard.data

import android.content.Context
import java.io.File

/** Plain settings + learned dictionary, local device only. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences(
        "zayi-keyboard", Context.MODE_PRIVATE)
    private val dictFile = File(context.filesDir, "learned-words.txt")

    var mode: KbMode
        get() = runCatching {
            KbMode.valueOf(prefs.getString("mode", "CURVED")!!)
        }.getOrDefault(KbMode.CURVED)
        set(v) = prefs.edit().putString("mode", v.name).apply()

    var splitVariant: SplitVariant
        get() = runCatching {
            SplitVariant.valueOf(
                prefs.getString("splitVariant", "THUMB")!!)
        }.getOrDefault(SplitVariant.THUMB)
        set(v) = prefs.edit().putString("splitVariant", v.name).apply()

    var language: KbLang
        get() = runCatching {
            KbLang.valueOf(prefs.getString("language", "MIXED")!!)
        }.getOrDefault(KbLang.MIXED)
        set(v) = prefs.edit().putString("language", v.name).apply()

    var numberRow: Boolean
        get() = prefs.getBoolean("numberRowV2", DEFAULT_NUMBER_ROW)
        set(v) = prefs.edit().putBoolean("numberRowV2", v).apply()
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(v) = prefs.edit().putBoolean("haptics", v).apply()
    var learn: Boolean
        get() = prefs.getBoolean("learn", true)
        set(v) = prefs.edit().putBoolean("learn", v).apply()
    var autocorrect: Boolean
        get() = prefs.getBoolean("autocorrect", true)
        set(v) = prefs.edit().putBoolean("autocorrect", v).apply()
    var suggestions: Boolean
        get() = prefs.getBoolean("suggestions", true)
        set(v) = prefs.edit().putBoolean("suggestions", v).apply()
    /** Key height scale 0.8..1.3 */
    var keyScale: Float
        get() = prefs.getFloat("keyScale", 1f)
        set(v) = prefs.edit().putFloat("keyScale", v).apply()
    var lastUpdateCheckMs: Long
        get() = prefs.getLong("lastUpdateCheckMs", 0L)
        set(v) = prefs.edit().putLong("lastUpdateCheckMs", v).apply()
    /** Server sync of learned words. Default OFF. */
    var syncEnabled: Boolean
        get() = prefs.getBoolean("syncEnabled", false)
        set(v) = prefs.edit().putBoolean("syncEnabled", v).apply()
    var syncUsername: String
        get() = prefs.getString("syncUsername", "")!!
        set(v) = prefs.edit().putString("syncUsername", v).apply()
    var keyPreview: Boolean
        get() = prefs.getBoolean("keyPreview", true)
        set(v) = prefs.edit().putBoolean("keyPreview", v).apply()
    var keySound: Boolean
        get() = prefs.getBoolean("keySound", false)
        set(v) = prefs.edit().putBoolean("keySound", v).apply()
    var glide: Boolean
        get() = prefs.getBoolean("glide", true)
        set(v) = prefs.edit().putBoolean("glide", v).apply()
    /** Clipboard history, newest first, capped. Local only. */
    var clips: List<String>
        get() = prefs.getString("clips", "")!!.split("\u0001")
            .filter { it.isNotEmpty() }
        set(v) = prefs.edit().putString("clips",
            v.distinct().take(12).joinToString("\u0001")).apply()
    var theme: KbTheme
        get() = runCatching {
            KbTheme.valueOf(prefs.getString("theme", "SYSTEM")!!)
        }.getOrDefault(KbTheme.SYSTEM)
        set(v) = prefs.edit().putString("theme", v.name).apply()
    var keyShape: KeyShape
        get() = runCatching {
            KeyShape.valueOf(prefs.getString("keyShape", "ELLIPSE")!!)
        }.getOrDefault(KeyShape.ROUNDED)
        set(v) = prefs.edit().putString("keyShape", v.name).apply()
    var suggestionShape: SuggestionShape
        get() = runCatching {
            SuggestionShape.valueOf(prefs.getString(
                "suggestionShape", "PILL")!!)
        }.getOrDefault(SuggestionShape.PILL)
        set(v) = prefs.edit().putString(
            "suggestionShape", v.name).apply()
    var toolbarStyle: ToolbarStyle
        get() = runCatching {
            ToolbarStyle.valueOf(prefs.getString(
                "toolbarStyle", "PILL")!!)
        }.getOrDefault(ToolbarStyle.PILL)
        set(v) = prefs.edit().putString(
            "toolbarStyle", v.name).apply()
    var keyBorders: Boolean
        get() = prefs.getBoolean("keyBorders", true)
        set(v) = prefs.edit().putBoolean("keyBorders", v).apply()
    /** Key label font scale 0.8..1.3 */
    var fontScale: Float
        get() = prefs.getFloat("fontScale", 1f)
        set(v) = prefs.edit().putFloat("fontScale", v).apply()
    var savedUpdateVersion: String
        get() = prefs.getString("savedUpdateVersion", "")!!
        set(v) = prefs.edit().putString("savedUpdateVersion", v).apply()

    fun loadDictionary(): LearnedDictionary {
        val dict = LearnedDictionary()
        if (dictFile.exists()) {
            runCatching { dict.importText(dictFile.readText()) }
        }
        return dict
    }

    fun saveDictionary(dict: LearnedDictionary) {
        runCatching {
            val tmp = File(dictFile.parent, "learned-words.tmp")
            tmp.writeText(dict.exportText())
            tmp.renameTo(dictFile)
        }
    }
}
