package com.example.healthassessment.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Database helper to manage user accounts, consent, assessments, surveys and chat history.
 */
class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        // Create tables
        val createUsers = """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT UNIQUE,
                password TEXT
            );
        """.trimIndent()
        db.execSQL(createUsers)

        val createConsent = """
            CREATE TABLE IF NOT EXISTS consent (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                consent_time TEXT,
                FOREIGN KEY(user_id) REFERENCES users(id)
            );
        """.trimIndent()
        db.execSQL(createConsent)

        val createAssessments = """
            CREATE TABLE IF NOT EXISTS assessments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                assessment_time TEXT,
                gad7_score INTEGER,
                gad7_category TEXT,
                phq9_score INTEGER,
                phq9_category TEXT,
                FOREIGN KEY(user_id) REFERENCES users(id)
            );
        """.trimIndent()
        db.execSQL(createAssessments)

        val createSurvey = """
            CREATE TABLE IF NOT EXISTS survey (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                assessment_id INTEGER,
                usability_rating INTEGER,
                feedback TEXT,
                FOREIGN KEY(assessment_id) REFERENCES assessments(id)
            );
        """.trimIndent()
        db.execSQL(createSurvey)

        val createMessages = """
            CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                message TEXT,
                is_user INTEGER,
                timestamp TEXT,
                FOREIGN KEY(user_id) REFERENCES users(id)
            );
        """.trimIndent()
        db.execSQL(createMessages)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // For simplicity drop existing tables and recreate
        db.execSQL("DROP TABLE IF EXISTS messages")
        db.execSQL("DROP TABLE IF EXISTS survey")
        db.execSQL("DROP TABLE IF EXISTS assessments")
        db.execSQL("DROP TABLE IF EXISTS consent")
        db.execSQL("DROP TABLE IF EXISTS users")
        onCreate(db)
    }

    fun addUser(username: String, password: String): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("username", username)
            put("password", password)
        }
        return db.insert("users", null, values)
    }

    fun addConsent(userId: Long) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("user_id", userId)
            put("consent_time", System.currentTimeMillis().toString())
        }
        db.insert("consent", null, values)
    }

    fun addAssessment(userId: Long, gadScore: Int, gadCategory: String, phqScore: Int, phqCategory: String): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("user_id", userId)
            put("assessment_time", System.currentTimeMillis().toString())
            put("gad7_score", gadScore)
            put("gad7_category", gadCategory)
            put("phq9_score", phqScore)
            put("phq9_category", phqCategory)
        }
        return db.insert("assessments", null, values)
    }

    fun addSurvey(assessmentId: Long, rating: Int, feedback: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("assessment_id", assessmentId)
            put("usability_rating", rating)
            put("feedback", feedback)
        }
        db.insert("survey", null, values)
    }

    fun addMessage(userId: Long, message: String, isUser: Boolean) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("user_id", userId)
            put("message", message)
            put("is_user", if (isUser) 1 else 0)
            put("timestamp", System.currentTimeMillis().toString())
        }
        db.insert("messages", null, values)
    }

    fun getMessages(userId: Long): List<MessageEntity> {
        val messages = mutableListOf<MessageEntity>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT message, is_user, timestamp FROM messages WHERE user_id = ? ORDER BY id ASC",
            arrayOf(userId.toString())
        )

        if (cursor.moveToFirst()) {
            do {
                val message = cursor.getString(cursor.getColumnIndexOrThrow("message"))
                val isUser = cursor.getInt(cursor.getColumnIndexOrThrow("is_user")) == 1
                val timestamp = cursor.getString(cursor.getColumnIndexOrThrow("timestamp"))
                messages.add(MessageEntity(message, isUser, timestamp))
            } while (cursor.moveToNext())
        }

        cursor.close()
        return messages
    }

    /** Model for chat messages stored in DB */
    data class MessageEntity(
        val message: String,
        val isUser: Boolean,
        val timestamp: String
    )


    companion object {
        private const val DB_NAME = "health_assessment.db"
        private const val DB_VERSION = 1
    }
}