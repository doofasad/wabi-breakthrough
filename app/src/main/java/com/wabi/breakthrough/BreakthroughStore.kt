package com.wabi.breakthrough

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class BreakthroughLogEntry(
    val timeMillis: Long,
    val numberDisplay: String,
    val source: String,
    val actionLabel: String,
    val reason: String
)

/**
 * On-device-only spike storage. No account, no server, no analytics.
 * Phone numbers stay in this app's private preferences on the phone.
 */
class BreakthroughStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var focusOn: Boolean
        get() = prefs.getBoolean(KEY_FOCUS, false)
        set(value) { prefs.edit().putBoolean(KEY_FOCUS, value).commit() }

    fun vips(): List<String> =
        prefs.getStringSet(KEY_VIPS, emptySet()).orEmpty().sorted()

    fun addVip(rawNumber: String): Boolean {
        val canonical = BreakthroughDecider.canonical(rawNumber)
        if (canonical.isEmpty()) return false
        val current = prefs.getStringSet(KEY_VIPS, emptySet()).orEmpty().toMutableSet()
        val added = current.add(canonical)
        if (added) prefs.edit().putStringSet(KEY_VIPS, current).commit()
        return added
    }

    fun removeVip(canonicalNumber: String) {
        val current = prefs.getStringSet(KEY_VIPS, emptySet()).orEmpty().toMutableSet()
        if (current.remove(canonicalNumber)) {
            prefs.edit().putStringSet(KEY_VIPS, current).commit()
        }
    }

    fun isVip(rawNumber: String): Boolean {
        val canonical = BreakthroughDecider.canonical(rawNumber)
        if (canonical.isEmpty()) return false
        return canonical in prefs.getStringSet(KEY_VIPS, emptySet()).orEmpty()
    }

    fun lastCallAt(rawNumber: String): Long {
        val canonical = BreakthroughDecider.canonical(rawNumber)
        if (canonical.isEmpty()) return 0L
        return prefs.getLong(KEY_LAST_PREFIX + canonical, 0L)
    }

    /** Records this call as the most recent one for its number. Call AFTER deciding. */
    fun recordCall(rawNumber: String, nowMillis: Long) {
        val canonical = BreakthroughDecider.canonical(rawNumber)
        if (canonical.isEmpty()) return
        prefs.edit().putLong(KEY_LAST_PREFIX + canonical, nowMillis).commit()
    }

    fun appendLog(entry: BreakthroughLogEntry) {
        val existing = logs().toMutableList()
        existing.add(entry)
        val trimmed = existing.takeLast(MAX_LOG_ENTRIES)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject()
                    .put("t", item.timeMillis)
                    .put("n", item.numberDisplay)
                    .put("s", item.source)
                    .put("a", item.actionLabel)
                    .put("r", item.reason)
            )
        }
        prefs.edit().putString(KEY_LOG, array.toString()).commit()
    }

    fun logs(): List<BreakthroughLogEntry> {
        val raw = prefs.getString(KEY_LOG, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val obj = array.optJSONObject(index) ?: JSONObject()
                BreakthroughLogEntry(
                    timeMillis = obj.optLong("t", 0L),
                    numberDisplay = obj.optString("n", ""),
                    source = obj.optString("s", ""),
                    actionLabel = obj.optString("a", ""),
                    reason = obj.optString("r", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clearLog() {
        prefs.edit().remove(KEY_LOG).commit()
    }

    companion object {
        private const val PREFS = "breakthrough_spike"
        private const val KEY_FOCUS = "focus_on"
        private const val KEY_VIPS = "vip_numbers"
        private const val KEY_LAST_PREFIX = "last_"
        private const val KEY_LOG = "log_json"
        private const val MAX_LOG_ENTRIES = 50
    }
}
