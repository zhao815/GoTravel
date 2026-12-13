package com.gotravel.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class GoTravelDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "gotravel.db", null, 4) {

    private val poDao = PoDaoImpl(this)
    private val postDao = PostDaoImpl(this)
    private val commentDao = CommentDaoImpl(this)
    private val tripDao = TripDaoImpl(this)
    private val matrixCacheDao = MatrixCacheDaoImpl(this)
    private val legDao = LegDaoImpl(this)

    fun poDao(): PoDao = poDao
    fun postDao(): PostDao = postDao
    fun commentDao(): CommentDao = commentDao
    fun tripDao(): TripDao = tripDao
    fun matrixCacheDao(): MatrixCacheDao = matrixCacheDao
    fun legDao(): LegDao = legDao

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pois (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                city TEXT NOT NULL,
                lat REAL NOT NULL,
                lng REAL NOT NULL,
                category TEXT NOT NULL,
                openTime TEXT,
                closeTime TEXT,
                closedDays TEXT,
                visitMinutes INTEGER,
                price TEXT,
                address TEXT NOT NULL,
                tags TEXT NOT NULL,
                coverImage TEXT,
                source TEXT NOT NULL,
                verified INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS posts (
                id TEXT PRIMARY KEY NOT NULL,
                poiId TEXT NOT NULL,
                authorId TEXT NOT NULL,
                content TEXT NOT NULL,
                images TEXT NOT NULL,
                rating INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                likeCount INTEGER NOT NULL,
                status TEXT NOT NULL,
                stayMinutes INTEGER,
                cost INTEGER,
                costKind TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS comments (
                id TEXT PRIMARY KEY NOT NULL,
                postId TEXT NOT NULL,
                authorId TEXT NOT NULL,
                content TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                parentId TEXT,
                poiId TEXT,
                rating INTEGER,
                stayMinutes INTEGER,
                cost INTEGER,
                costKind TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS trips (
                id TEXT PRIMARY KEY NOT NULL,
                userId TEXT NOT NULL,
                city TEXT NOT NULL,
                startType TEXT NOT NULL,
                startPoiId TEXT,
                startLat REAL,
                startLng REAL,
                startName TEXT,
                poiIds TEXT NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS matrix_cache (
                key TEXT PRIMARY KEY NOT NULL,
                matrixJson TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        createLegCache(db)
    }

    private fun createLegCache(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS leg_cache (
                key TEXT PRIMARY KEY NOT NULL,
                km REAL NOT NULL,
                minutes REAL NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS matrix_cache")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS matrix_cache (
                key TEXT PRIMARY KEY NOT NULL,
                matrixJson TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        createLegCache(db)
        if (oldVersion < 3) {
            listOf(
                "poiId TEXT",
                "rating INTEGER",
                "stayMinutes INTEGER",
                "cost INTEGER",
                "costKind TEXT"
            ).forEach { col ->
                runCatching { db.execSQL("ALTER TABLE comments ADD COLUMN $col") }
            }
        }
        if (oldVersion < 4) {
            listOf(
                "stayMinutes INTEGER",
                "cost INTEGER",
                "costKind TEXT"
            ).forEach { col ->
                runCatching { db.execSQL("ALTER TABLE posts ADD COLUMN $col") }
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: GoTravelDatabase? = null

        fun get(context: Context): GoTravelDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: GoTravelDatabase(context).also { INSTANCE = it }
            }
    }
}
