package com.headachediary.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

suspend fun DiaryDatabase.runInTransactionSuspend(block: suspend () -> Unit) = withTransaction { block() }

/** Формат полной копии дневника. */
object Backup {
    private const val FORMAT = "headache-diary"
    private const val VERSION = 2

    class Data(
        val attacks: List<Attack>,
        val medications: List<String>,
        val tests: List<TestResult>,
        val courses: List<Course>,
        val customTriggers: List<String> = emptyList(),
    )

    fun toJson(
        attacks: List<Attack>,
        medications: List<String>,
        tests: List<TestResult>,
        courses: List<Course>,
        settings: AppSettings,
    ): String {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("scaleMax", settings.scaleMax)
            .put("medications", JSONArray(medications))
            .put("customTriggers", JSONArray(settings.customTriggers))
            .put("attacks", JSONArray().apply { attacks.forEach { put(attackToJson(it)) } })
            .put("tests", JSONArray().apply {
                tests.forEach { t ->
                    put(
                        JSONObject()
                            .put("id", t.id)
                            .put("type", t.type.name)
                            .put("timeMillis", t.timeMillis)
                            .put("score", t.score)
                            .put("answers", JSONArray(t.answers))
                    )
                }
            })
            .put("courses", JSONArray().apply {
                courses.forEach { c ->
                    put(
                        JSONObject()
                            .put("id", c.id)
                            .put("name", c.name)
                            .put("startDay", c.startDay)
                            .apply {
                                c.dose?.let { put("dose", it) }
                                c.endDay?.let { put("endDay", it) }
                            }
                    )
                }
            })
        return root.toString(2)
    }

    fun fromJson(json: String): Data {
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "Это не файл дневника головной боли" }
        val attacksJson = root.getJSONArray("attacks")
        val attacks = List(attacksJson.length()) { jsonToAttack(attacksJson.getJSONObject(it)) }
        val medsJson = root.optJSONArray("medications") ?: JSONArray()
        val meds = List(medsJson.length()) { medsJson.getString(it) }
        val testsJson = root.optJSONArray("tests") ?: JSONArray()
        val tests = List(testsJson.length()) { i ->
            val o = testsJson.getJSONObject(i)
            TestResult(
                id = o.optLong("id", 0L),
                type = TestType.entries.firstOrNull { it.name == o.optString("type") } ?: TestType.MIDAS,
                timeMillis = o.getLong("timeMillis"),
                score = o.getInt("score"),
                answers = o.optStrings("answers"),
            )
        }
        val coursesJson = root.optJSONArray("courses") ?: JSONArray()
        val courses = List(coursesJson.length()) { i ->
            val o = coursesJson.getJSONObject(i)
            Course(
                id = o.optLong("id", 0L),
                name = o.getString("name"),
                dose = o.optStringOrNull("dose"),
                startDay = o.getLong("startDay"),
                endDay = if (o.has("endDay") && !o.isNull("endDay")) o.getLong("endDay") else null,
            )
        }
        val customTriggers = root.optStrings("customTriggers")
        return Data(attacks, meds, tests, courses, customTriggers)
    }

    private fun attackToJson(a: Attack) = JSONObject().apply {
        put("id", a.id)
        put("epochDay", a.epochDay)
        put("timeMillis", a.timeMillis)
        put("quick", a.quick)
        put("mode", a.mode.name)
        put("medications", Converters.medsToJsonArray(a.medications))
        a.relief?.let { put("relief", it.name) }
        a.intensity?.let { put("intensity", it) }
        a.scaleMax?.let { put("scaleMax", it) }
        a.note?.let { put("note", it) }
        put("locations", JSONArray(a.locations))
        put("painTypes", JSONArray(a.painTypes))
        put("symptoms", JSONArray(a.symptoms))
        put("triggers", JSONArray(a.triggers))
        a.duration?.let { put("duration", it) }
    }

    private fun jsonToAttack(o: JSONObject) = Attack(
        id = o.optLong("id", 0L),
        epochDay = o.getLong("epochDay"),
        timeMillis = o.getLong("timeMillis"),
        quick = o.optBoolean("quick", false),
        mode = QuestionnaireMode.entries.firstOrNull { it.name == o.optString("mode") }
            ?: QuestionnaireMode.STANDARD,
        medications = o.optJSONArray("medications")?.let { Converters.jsonArrayToMeds(it) } ?: emptyList(),
        relief = Relief.entries.firstOrNull { it.name == o.optStringOrNull("relief") },
        intensity = if (o.has("intensity")) o.getInt("intensity") else null,
        scaleMax = if (o.has("scaleMax")) o.getInt("scaleMax") else null,
        note = o.optStringOrNull("note"),
        locations = o.optStrings("locations"),
        painTypes = o.optStrings("painTypes"),
        symptoms = o.optStrings("symptoms"),
        triggers = o.optStrings("triggers"),
        duration = o.optStringOrNull("duration"),
    )

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null

    private fun JSONObject.optStrings(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return List(array.length()) { array.getString(it) }
    }
}
