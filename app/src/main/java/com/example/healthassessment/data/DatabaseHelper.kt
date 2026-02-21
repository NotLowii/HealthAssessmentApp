package com.example.healthassessment.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        // 1. Create Users Table
        val createUsers = """
            CREATE TABLE IF NOT EXISTS $TABLE_USERS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_SCHOOL_ID TEXT UNIQUE, 
                $COLUMN_USER_NAME TEXT,
                $COLUMN_USER_PASSWORD TEXT
            );
        """.trimIndent()
        db.execSQL(createUsers)

        // 2. Create Consent Table
        val createConsent = """
            CREATE TABLE IF NOT EXISTS consent (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                consent_time TEXT,
                FOREIGN KEY(user_id) REFERENCES $TABLE_USERS($COLUMN_ID)
            );
        """.trimIndent()
        db.execSQL(createConsent)

        // 3. Create Assessments Table
        val createAssessments = """
            CREATE TABLE IF NOT EXISTS assessments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                assessment_time TEXT,
                gad7_score INTEGER,
                gad7_category TEXT,
                phq9_score INTEGER,
                phq9_category TEXT,
                FOREIGN KEY(user_id) REFERENCES $TABLE_USERS($COLUMN_ID)
            );
        """.trimIndent()
        db.execSQL(createAssessments)

        // 4. Create Survey Table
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

        // 5. Create Messages Table
        val createMessages = """
            CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                message TEXT,
                is_user INTEGER,
                timestamp TEXT,
                FOREIGN KEY(user_id) REFERENCES $TABLE_USERS($COLUMN_ID)
            );
        """.trimIndent()
        db.execSQL(createMessages)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS messages")
        db.execSQL("DROP TABLE IF EXISTS survey")
        db.execSQL("DROP TABLE IF EXISTS assessments")
        db.execSQL("DROP TABLE IF EXISTS consent")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_USERS")
        onCreate(db)
    }

    // ✅ FIXED: Now uses the constants defined in companion object
    // ✅ FIX: Save the Server ID specifically
    fun addUser(user: User): Boolean {
        val db = this.writableDatabase
        val values = ContentValues()

        // IMPORTANT: Force the local DB to use the Server's ID
        if (user.id != -1L) {
            values.put(COLUMN_ID, user.id)
        }

        values.put(COLUMN_USER_NAME, user.username)
        values.put(COLUMN_USER_PASSWORD, user.password)
        values.put(COLUMN_SCHOOL_ID, user.schoolId)

        return try {
            // Use REPLACE to update if the user already exists (prevents duplicates)
            val result = db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.close()
            result != -1L
        } catch (e: Exception) {
            db.close()
            e.printStackTrace()
            false
        }
    }

    fun getSchoolId(userId: Long): String? {
        val db = this.readableDatabase
        val cursor = db.rawQuery("SELECT $COLUMN_SCHOOL_ID FROM $TABLE_USERS WHERE $COLUMN_ID = ?", arrayOf(userId.toString()))
        var schoolId: String? = null
        if (cursor.moveToFirst()) {
            schoolId = cursor.getString(0)
        }
        cursor.close()
        db.close()
        return schoolId
    }

    // ✅ FIXED: Query now selects correct column "username" instead of "name"
    fun getUsername(userId: Long): String? {
        val db = this.readableDatabase
        val cursor = db.rawQuery("SELECT $COLUMN_USER_NAME FROM $TABLE_USERS WHERE $COLUMN_ID = ?", arrayOf(userId.toString()))
        var name: String? = null
        if (cursor.moveToFirst()) {
            name = cursor.getString(0)
        }
        cursor.close()
        db.close()
        return name
    }

    fun updateUserInfo(userId: Long, username: String, password: String?): Boolean {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_USER_NAME, username)
            if (!password.isNullOrEmpty()) {
                put(COLUMN_USER_PASSWORD, password)
            }
        }
        val rows = db.update(TABLE_USERS, values, "$COLUMN_ID = ?", arrayOf(userId.toString()))
        db.close()
        return rows > 0
    }

    fun addConsent(userId: Long) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("user_id", userId)
            put("consent_time", System.currentTimeMillis().toString())
        }
        db.insert("consent", null, values)
        db.close()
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
        db.close()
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
        db.close()
        return messages
    }

    fun clearMessages(userId: Long) {
        val db = writableDatabase
        db.delete("messages", "user_id = ?", arrayOf(userId.toString()))
        db.close()
    }

    // ✅ Data Classes
    data class MessageEntity(val message: String, val isUser: Boolean, val timestamp: String)

    // ✅ Constants & User Data Class (Added to fix red errors)
    companion object {
        private const val DB_NAME = "health_assessment.db"
        private const val DB_VERSION = 2

        // Table & Columns
        const val TABLE_USERS = "users"
        const val COLUMN_ID = "id"
        const val COLUMN_SCHOOL_ID = "school_id"
        const val COLUMN_USER_NAME = "username"
        const val COLUMN_USER_PASSWORD = "password"
    }
}

// ✅ Added User class here so 'addUser(user: User)' works
data class User(
    val id: Long = -1,
    val schoolId: String,
    val username: String,
    val password: String
)