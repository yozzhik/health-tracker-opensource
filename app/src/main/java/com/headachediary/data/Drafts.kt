package com.headachediary.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Ответы незавершённого опросника. */
data class QuestionnaireDraft(
    val mode: QuestionnaireMode,
    val medsAnswered: Boolean,
    val medications: List<MedIntake>,
    val relief: Relief?,
    val intensity: Int?,
    val note: String,
    val duration: String?,
    val minuteOfDay: Int,
    val locations: List<String>,
    val painTypes: List<String>,
    val symptoms: List<String>,
    val triggers: List<String>,
    val day: Long? = null,
    val newMedicine: String = "",
    val newTrigger: String = "",
)

/** Черновики опросника: закрытие приложения не теряет ответы. Хранятся сутки. */
object Drafts {
    private const val PREFS = "questionnaire_drafts"
    private const val MAX_AGE_MS = 24 * 3_600_000L

    fun key(day: Long, attackId: Long): String = if (attackId > 0) "attack_$attackId" else "day_$day"

    fun load(context: Context, key: String): QuestionnaireDraft? {
        val raw = prefs(context).getString(key, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            if (System.currentTimeMillis() - o.getLong("savedAt") > MAX_AGE_MS) return null
            QuestionnaireDraft(
                mode = QuestionnaireMode.entries.firstOrNull { it.name == o.optString("mode") } ?: QuestionnaireMode.STANDARD,
                medsAnswered = o.optBoolean("medsAnswered"),
                medications = Converters.jsonArrayToMeds(o.optJSONArray("medications") ?: JSONArray()),
                relief = Relief.entries.firstOrNull { it.name == o.optString("relief") },
                intensity = if (o.has("intensity")) o.getInt("intensity") else null,
                note = o.optString("note"),
                duration = if (o.has("duration")) o.getString("duration") else null,
                minuteOfDay = o.getInt("minuteOfDay"),
                locations = o.strings("locations"),
                painTypes = o.strings("painTypes"),
                symptoms = o.strings("symptoms"),
                triggers = o.strings("triggers"),
                day = if (o.has("day")) o.getLong("day") else null,
                newMedicine = o.optString("newMedicine"),
                newTrigger = o.optString("newTrigger"),
            )
        }.getOrNull()
    }

    fun save(context: Context, key: String, d: QuestionnaireDraft) {
        val o = JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("mode", d.mode.name)
            .put("medsAnswered", d.medsAnswered)
            .put("medications", Converters.medsToJsonArray(d.medications))
            .put("note", d.note)
            .put("minuteOfDay", d.minuteOfDay)
            .put("locations", JSONArray(d.locations))
            .put("painTypes", JSONArray(d.painTypes))
            .put("symptoms", JSONArray(d.symptoms))
            .put("triggers", JSONArray(d.triggers))
            .put("newMedicine", d.newMedicine)
            .put("newTrigger", d.newTrigger)
        d.day?.let { o.put("day", it) }
        d.relief?.let { o.put("relief", it.name) }
        d.intensity?.let { o.put("intensity", it) }
        d.duration?.let { o.put("duration", it) }
        prefs(context).edit().putString(key, o.toString()).apply()
    }

    fun clear(context: Context, key: String) {
        prefs(context).edit().remove(key).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun JSONObject.strings(key: String): List<String> {
        val a = optJSONArray(key) ?: return emptyList()
        return List(a.length()) { a.getString(it) }
    }
}
