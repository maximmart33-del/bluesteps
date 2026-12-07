package com.bluesteps.pedometer

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

data class DayRecord(
    val date: String,
    val steps: Int,
    val goal: Int
) {
    val isGoalReached: Boolean get() = steps >= goal && goal > 0
}

data class AllTimeStats(
    val totalSteps: Long,
    val totalFlames: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val maxDay: DayRecord?,
    val minActiveDay: DayRecord?
)

class StepDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "bluesteps.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE daily_steps (
                date TEXT PRIMARY KEY,
                steps INTEGER NOT NULL,
                goal INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations
    }

    @Synchronized
    fun getRecord(date: String, defaultGoal: Int): DayRecord {
        val db = readableDatabase
        db.rawQuery(
            "SELECT steps, goal FROM daily_steps WHERE date = ?",
            arrayOf(date)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return DayRecord(date, cursor.getInt(0), cursor.getInt(1))
            }
        }
        return DayRecord(date, 0, defaultGoal)
    }

    @Synchronized
    fun setSteps(date: String, steps: Int, goal: Int) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("date", date)
            put("steps", steps.coerceAtLeast(0))
            put("goal", goal.coerceAtLeast(100))
        }
        db.insertWithOnConflict("daily_steps", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun updateTodayGoal(date: String, newGoal: Int) {
        val current = getRecord(date, newGoal)
        setSteps(date, current.steps, newGoal)
    }

    @Synchronized
    fun addSteps(date: String, delta: Int, currentGoal: Int): Int {
        if (delta <= 0) return getRecord(date, currentGoal).steps
        val current = getRecord(date, currentGoal)
        val updated = current.steps + delta
        setSteps(date, updated, currentGoal)
        return updated
    }

    @Synchronized
    fun getRecordsBetween(startDate: String, endDate: String): Map<String, DayRecord> {
        val result = LinkedHashMap<String, DayRecord>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT date, steps, goal FROM daily_steps WHERE date >= ? AND date <= ? ORDER BY date ASC",
            arrayOf(startDate, endDate)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rec = DayRecord(cursor.getString(0), cursor.getInt(1), cursor.getInt(2))
                result[rec.date] = rec
            }
        }
        return result
    }

    @Synchronized
    fun getAllRecordsDesc(): List<DayRecord> {
        val result = ArrayList<DayRecord>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT date, steps, goal FROM daily_steps ORDER BY date DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(DayRecord(cursor.getString(0), cursor.getInt(1), cursor.getInt(2)))
            }
        }
        return result
    }

    @Synchronized
    fun getAllTimeStats(currentGoal: Int): AllTimeStats {
        val all = getAllRecordsDesc()
        var totalSteps = 0L
        var totalFlames = 0
        var maxDay: DayRecord? = null
        var minActiveDay: DayRecord? = null

        val goalReachedDates = HashSet<LocalDate>()

        for (rec in all) {
            totalSteps += rec.steps
            if (rec.isGoalReached) {
                totalFlames++
                runCatching { goalReachedDates.add(StepUtils.keyToDate(rec.date)) }
            }
            if (rec.steps > 0) {
                if (maxDay == null || rec.steps > maxDay.steps) {
                    maxDay = rec
                }
                if (minActiveDay == null || rec.steps < minActiveDay.steps) {
                    minActiveDay = rec
                }
            }
        }

        // Calculate current streak (counting backwards from today, or yesterday if today not finished yet)
        val today = LocalDate.now()
        var currentStreak = 0
        var cursorDate = if (goalReachedDates.contains(today)) today else today.minusDays(1)
        while (goalReachedDates.contains(cursorDate)) {
            currentStreak++
            cursorDate = cursorDate.minusDays(1)
        }

        // Calculate best streak
        val sortedDates = goalReachedDates.sorted()
        var bestStreak = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sortedDates) {
            if (prev != null && prev.plusDays(1) == d) {
                run++
            } else {
                run = 1
            }
            if (run > bestStreak) bestStreak = run
            prev = d
        }

        return AllTimeStats(
            totalSteps = totalSteps,
            totalFlames = totalFlames,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            maxDay = maxDay,
            minActiveDay = minActiveDay
        )
    }
}
