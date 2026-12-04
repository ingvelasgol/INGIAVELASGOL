package com.velas.study

import android.content.*
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.navigation.NavController
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

import android.app.Application
import android.content.SharedPreferences
import androidx.room.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.Flow

@Entity data class ChatMsg(@PrimaryKey(autoGenerate = true) val id: Long = 0, val role: String, val text: String, val ts: Long = System.currentTimeMillis())
@Entity data class Doc(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val path: String, val fav: Boolean = false, val lastPage: Int = 0)
@Entity data class Notebook(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String)
@Entity data class NbPage(@PrimaryKey(autoGenerate = true) val id: Long = 0, val notebookId: Long, val paper: String = "grid", val strokes: String = "")
@Entity data class Flash(@PrimaryKey(autoGenerate = true) val id: Long = 0, val q: String, val a: String, val interval: Int = 0, val ease: Double = 2.5, val due: Long = 0, val reviews: Int = 0)
@Entity data class Task(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val due: String = "", val exam: Boolean = false, val done: Boolean = false)
@Entity data class MNode(@PrimaryKey(autoGenerate = true) val id: Long = 0, val parentId: Long = 0, val text: String)
@Entity data class Session(@PrimaryKey(autoGenerate = true) val id: Long = 0, val kind: String, val minutes: Int = 0, val correct: Int = 0, val total: Int = 0, val ts: Long = System.currentTimeMillis())

@Dao interface AppDao {
    @Query("SELECT * FROM ChatMsg ORDER BY id") fun msgs(): Flow<List<ChatMsg>>
    @Query("SELECT * FROM ChatMsg ORDER BY id") suspend fun msgsOnce(): List<ChatMsg>
    @Insert suspend fun insMsg(m: ChatMsg): Long
    @Query("DELETE FROM ChatMsg") suspend fun clearChat()

    @Query("SELECT * FROM Doc ORDER BY fav DESC, id DESC") fun docs(): Flow<List<Doc>>
    @Query("SELECT * FROM Doc WHERE id = :id") suspend fun docById(id: Long): Doc?
    @Insert suspend fun insDoc(d: Doc): Long
    @Upsert suspend fun upDoc(d: Doc)
    @Delete suspend fun delDoc(d: Doc)

    @Query("SELECT * FROM Notebook ORDER BY id DESC") fun notebooks(): Flow<List<Notebook>>
    @Insert suspend fun insNb(n: Notebook): Long
    @Delete suspend fun delNb(n: Notebook)
    @Query("DELETE FROM NbPage WHERE notebookId = :id") suspend fun delPagesOf(id: Long)
    @Query("SELECT * FROM NbPage WHERE notebookId = :id ORDER BY id") fun pages(id: Long): Flow<List<NbPage>>
    @Query("SELECT * FROM NbPage WHERE notebookId = :id ORDER BY id") suspend fun pagesOnce(id: Long): List<NbPage>
    @Insert suspend fun insPage(p: NbPage): Long
    @Upsert suspend fun upPage(p: NbPage)
    @Delete suspend fun delPage(p: NbPage)

    @Query("SELECT * FROM Flash ORDER BY id DESC") fun flashes(): Flow<List<Flash>>
    @Insert suspend fun insFlash(c: Flash): Long
    @Upsert suspend fun upFlash(c: Flash)
    @Delete suspend fun delFlash(c: Flash)

    @Query("SELECT * FROM Task ORDER BY done, due") fun tasks(): Flow<List<Task>>
    @Insert suspend fun insTask(t: Task): Long
    @Upsert suspend fun upTask(t: Task)
    @Delete suspend fun delTask(t: Task)

    @Query("SELECT * FROM MNode ORDER BY id") fun nodes(): Flow<List<MNode>>
    @Insert suspend fun insNode(n: MNode): Long
    @Query("DELETE FROM MNode WHERE id IN (:ids)") suspend fun delNodes(ids: List<Long>)
    @Query("DELETE FROM MNode") suspend fun clearNodes()

    @Query("SELECT * FROM Session ORDER BY id") fun sessions(): Flow<List<Session>>
    @Insert suspend fun insSession(s: Session): Long
}

@Database(entities = [ChatMsg::class, Doc::class, Notebook::class, NbPage::class, Flash::class, Task::class, MNode::class, Session::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() { abstract fun dao(): AppDao }

object Graph {
    lateinit var db: AppDb
    lateinit var prefs: SharedPreferences
    val dao: AppDao get() = db.dao()
    fun key() = prefs.getString("gemini", "") ?: ""
    fun ytKey() = prefs.getString("yt", "") ?: ""
    fun model() = (prefs.getString("model", "") ?: "").ifBlank { "gemini-flash-latest" }
    fun init(c: android.content.Context) {
        db = Room.databaseBuilder(c, AppDb::class.java, "velas.db").build()
        prefs = try {
            EncryptedSharedPreferences.create(c, "secure", MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        } catch (e: Exception) { c.getSharedPreferences("plain", 0) }
    }
}

class VelasApp : Application() { override fun onCreate() { super.onCreate(); Graph.init(this) } }
