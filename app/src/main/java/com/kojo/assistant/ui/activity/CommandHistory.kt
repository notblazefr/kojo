package com.kojo.assistant.ui.activity

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CommandHistoryEntry(
    val command: String,
    val outcome: String,
    val timestamp: Long,
)

object CommandHistory {
    private const val PREFS = "kojo_command_history"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ENTRIES = 50

    @Synchronized
    fun record(context: Context, command: String, outcome: String) {
        val cleanCommand = command.trim().take(300)
        if (cleanCommand.isBlank()) return
        val entries = readJson(context)
        val updated = JSONArray().put(
            JSONObject()
                .put("command", cleanCommand)
                .put("outcome", outcome.take(160))
                .put("timestamp", System.currentTimeMillis())
        )
        for (index in 0 until minOf(entries.length(), MAX_ENTRIES - 1)) {
            updated.put(entries.getJSONObject(index))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, updated.toString())
            .apply()
    }

    fun read(context: Context): List<CommandHistoryEntry> {
        val entries = readJson(context)
        return buildList {
            for (index in 0 until entries.length()) {
                val item = entries.optJSONObject(index) ?: continue
                val command = item.optString("command").takeIf { it.isNotBlank() } ?: continue
                add(
                    CommandHistoryEntry(
                        command = command,
                        outcome = item.optString("outcome", "Recorded"),
                        timestamp = item.optLong("timestamp"),
                    )
                )
            }
        }
    }

    private fun readJson(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, null)
        return runCatching { JSONArray(raw ?: "[]") }.getOrElse { JSONArray() }
    }
}
