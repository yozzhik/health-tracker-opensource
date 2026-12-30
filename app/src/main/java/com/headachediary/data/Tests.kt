package com.headachediary.data

import androidx.room.Entity
import androidx.room.PrimaryKey

// Keep legacy identifiers stable for Room and backup compatibility.
enum class TestType(val title: String) {
    MIDAS("MIDAS"),
    HIT6("HIT-6"),
}

/** Результат теста. answers — ответы по порядку вопросов (числа строкой). */
@Entity(tableName = "test_results")
data class TestResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TestType,
    val timeMillis: Long,
    val score: Int,
    val answers: List<String>,
)

/** Профилактический курс лечения (ежедневный препарат, назначенный врачом). */
@Entity(tableName = "courses")
data class Course(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dose: String? = null,
    val startDay: Long,
    /** null — курс продолжается. */
    val endDay: Long? = null,
)
