package com.melihgurlek.ticket

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.melihgurlek.ticket.data.Db
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens a database made exactly as version 1 made it, with the user's data in it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {
    @Test fun `version 1 keeps everything and asks for a refresh`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val schema = Json.parseToJsonElement(File("schemas/com.melihgurlek.ticket.data.Db/1.json").readText()).jsonObject["database"]!!.jsonObject
        context.openOrCreateDatabase("old.db", 0, null).use { db ->
            for (e in schema["entities"]!!.jsonArray.map { it.jsonObject }) {
                val table = e["tableName"]!!.jsonPrimitive.content
                val statements = listOf(e["createSql"]!!) + e["indices"]?.jsonArray.orEmpty().map { it.jsonObject["createSql"]!! }
                statements.forEach { db.execSQL(it.jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL("INSERT INTO titles (id, source, kind, sourceId, isAnime, name, ended, fetchedAt, tint) VALUES (5, 'tmdb', 'SHOW', 7, 0, 'Gibi', 0, 999, 3)")
            db.execSQL("INSERT INTO episodes (titleId, episodeId, season, number, name) VALUES (5, 70, 1, 1, 'e')")
            db.execSQL("INSERT INTO entries (titleId, listing, rating, note, addedAt, activeAt) VALUES (5, 'WATCHING', 4, 'iyi', 1, 2)")
            db.execSQL("INSERT INTO watches (titleId, episodeId, season, number, watchedAt) VALUES (5, 70, 1, 1, 12345)")
            db.version = 1
        }
        val db = Room.databaseBuilder(context, Db::class.java, "old.db").allowMainThreadQueries().build()
        val title = db.dao().listed().single()
        assertEquals("Gibi", title.name)
        assertEquals(3, title.tint)
        assertEquals(0L, title.fetchedAt)
        assertEquals("iyi", db.dao().entry(5)!!.note)
        assertEquals(12345L, db.dao().watchesOf(5).single().watchedAt)
        assertEquals(1, db.dao().episodesOf(5).size)
        db.close()
    }
}
