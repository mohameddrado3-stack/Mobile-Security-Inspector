package com.msi.inspector.data.history

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.net.IDN
import java.net.URI
import java.util.Locale

data class SecurityInspectionHistoryEntry(
    val id: String,
    val type: String,
    val target: String,
    val verdict: String,
    val score: Int?,
    val scannedAt: Long
)

class SecurityInspectionHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun record(
        type: String,
        target: String,
        verdict: String,
        score: Int?
    ) {
        val safeType = type.takeIf { it == TYPE_APK || it == TYPE_WEB } ?: return
        val safeTarget = sanitizeTarget(safeType, target) ?: return

        val records = load().toMutableList()
        records.add(
            0,
            SecurityInspectionHistoryEntry(
                id = UUID.randomUUID().toString(),
                type = safeType,
                target = safeTarget,
                verdict = verdict.take(MAX_VERDICT_LENGTH),
                score = score?.coerceIn(0, 100),
                scannedAt = System.currentTimeMillis()
            )
        )

        val json = JSONArray()
        records.distinctBy { "${it.type}|${it.target}|${it.verdict}|${it.score}" }
            .take(MAX_RECORDS)
            .forEach { entry ->
                json.put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("type", entry.type)
                        put("target", entry.target)
                        put("verdict", entry.verdict)
                        put("score", entry.score ?: JSONObject.NULL)
                        put("scannedAt", entry.scannedAt)
                    }
                )
            }
        preferences.edit().putString(KEY_RECORDS, json.toString()).apply()
    }

    @Synchronized
    fun load(type: String? = null): List<SecurityInspectionHistoryEntry> {
        val json = runCatching {
            JSONArray(preferences.getString(KEY_RECORDS, "[]"))
        }.getOrNull() ?: JSONArray()

        return buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val entryType = item.optString("type")
                if (entryType != TYPE_APK && entryType != TYPE_WEB) continue
                if (type != null && entryType != type) continue
                val scoreValue = item.opt("score")
                add(
                    SecurityInspectionHistoryEntry(
                        id = item.optString("id"),
                        type = entryType,
                        target = item.optString("target"),
                        verdict = item.optString("verdict"),
                        score = if (scoreValue == null || scoreValue == JSONObject.NULL) {
                            null
                        } else {
                            item.optInt("score").coerceIn(0, 100)
                        },
                        scannedAt = item.optLong("scannedAt")
                    )
                )
            }
        }
    }

    @Synchronized
    fun clear(type: String? = null) {
        if (type == null) {
            preferences.edit().remove(KEY_RECORDS).apply()
            return
        }
        val json = JSONArray()
        load().filterNot { it.type == type }.forEach { entry ->
            json.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("type", entry.type)
                    put("target", entry.target)
                    put("verdict", entry.verdict)
                    put("score", entry.score ?: JSONObject.NULL)
                    put("scannedAt", entry.scannedAt)
                }
            )
        }
        preferences.edit().putString(KEY_RECORDS, json.toString()).apply()
    }

    private fun sanitizeTarget(type: String, rawTarget: String): String? {
        val trimmed = rawTarget.trim()
        if (trimmed.isBlank()) return null
        return when (type) {
            TYPE_WEB -> {
                val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
                val host = runCatching { URI(candidate).host }.getOrNull() ?: return null
                runCatching { IDN.toASCII(host).lowercase(Locale.ROOT) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_TARGET_LENGTH }
            }
            TYPE_APK -> trimmed
                .takeIf { it.matches(Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")) }
                ?.takeIf { it.length <= MAX_TARGET_LENGTH }
            else -> null
        }
    }

    companion object {
        const val TYPE_APK = "apk"
        const val TYPE_WEB = "web"
        private const val PREFERENCES_NAME = "msi_security_inspection_history"
        private const val KEY_RECORDS = "records"
        private const val MAX_RECORDS = 50
        private const val MAX_TARGET_LENGTH = 180
        private const val MAX_VERDICT_LENGTH = 60
    }
}
