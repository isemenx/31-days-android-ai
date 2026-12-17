package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.InputData
import com.isem.thirtyonedaysofandroidai.domain.EMBEDDING_FILE_NAME
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
import com.isem.thirtyonedaysofandroidai.domain.LimitStore
import com.isem.thirtyonedaysofandroidai.domain.PairStore
import com.isem.thirtyonedaysofandroidai.domain.ReleaseGate
import com.isem.thirtyonedaysofandroidai.domain.ScoredPair
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.normalize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// Day 16 "Meaning as numbers", from the course: EmbeddingGemma 2 turns a sentence into a vector on
// the phone, with LiteRT-LM's EmbeddingEngine on the CPU.

const val EMBED_TAG = "Embed"

fun embeddingFile(context: Context): File = File(modelsFolder(context), EMBEDDING_FILE_NAME)

/**
 * The course's Embedder. The first call loads the model, so it is slow; later calls are fast. The
 * Mutex lets one request run at a time, and [close] waits for it. One app-wide instance (Koin single).
 */
class LiteRtEmbedder(
    private val model: File,
    private val cacheDir: File,
    private val background: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : TextEmbedder {
    private var engine: EmbeddingEngine? = null
    private val lock = Mutex() // one request at a time

    override val modelId get() = "${model.name}:${model.length()}"
    override val isAvailable get() = model.isFile
    override val isLoaded get() = engine != null

    private fun readyEngine(): EmbeddingEngine = engine ?: run {
        val start = now()
        EmbeddingEngine(
            EmbeddingEngineConfig(
                modelPath = model.absolutePath,
                backend = Backend.CPU(),
                cacheDir = cacheDir.absolutePath,
            )
        ).also {
            try {
                it.initialize()
            } catch (e: Throwable) {
                // An engine whose initialize() threw is never stored, so it is never closed twice.
                Log.w(EMBED_TAG, "Load failed: ${e.javaClass.simpleName}: ${e.message}")
                throw e
            }
            engine = it
            Log.d(EMBED_TAG, "Loaded $modelId in ${now() - start} ms")
        }
    }

    private suspend fun embed(input: String): FloatArray = withContext(background) {
        lock.withLock {
            normalize(readyEngine().computeEmbedding(listOf(InputData.Text(input))).embedding)
        }
    }

    // The prefix tells the model what the text is for.
    override suspend fun forSimilarity(text: String) = embed("task: sentence similarity | query: ${text.trim()}")
    override suspend fun forQuery(text: String) = embed("task: search result | query: ${text.trim()}")
    override suspend fun forDocument(title: String, text: String) =
        embed("title: ${title.ifBlank { "none" }} | text: ${text.trim()}")

    private val gate = ReleaseGate {
        withContext(background) {
            lock.withLock {
                engine?.close()
                engine = null
            }
        }
    }

    override suspend fun <T> using(block: suspend () -> T): T = gate.using(block)

    /** Waits for a running batch ([using]), so the background never reloads the model halfway through it. */
    override suspend fun close() = gate.release()
}

// --- The Meaning lab history, in the notes database ---

@Entity(tableName = "pairs")
data class PairEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val a: String,
    val b: String,
    val score: Float,
    val same: Boolean,
    val createdAt: Long,
)

@Dao
interface PairDao {
    @Insert suspend fun insert(pair: PairEntity): Long
    @Query("SELECT * FROM pairs ORDER BY score DESC, id DESC") fun all(): Flow<List<PairEntity>>
    @Query("UPDATE pairs SET same = :same WHERE id = :id") suspend fun setSame(id: Long, same: Boolean)
    @Query("UPDATE pairs SET score = :score WHERE id = :id") suspend fun setScore(id: Long, score: Float)
    @Query("DELETE FROM pairs") suspend fun clear()
}

/** Version 2 adds the Meaning lab's pairs; the Day 15 notes stay. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pairs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`a` TEXT NOT NULL, `b` TEXT NOT NULL, `score` REAL NOT NULL, `same` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)"
        )
    }
}

class RoomPairStore(private val dao: PairDao, private val now: () -> Long = System::currentTimeMillis) : PairStore {
    override fun all(): Flow<List<ScoredPair>> = dao.all().map { list ->
        list.map { ScoredPair(it.id, it.a, it.b, it.score, it.same, it.createdAt) }
    }

    override suspend fun add(pair: ScoredPair): Long =
        dao.insert(PairEntity(a = pair.a, b = pair.b, score = pair.score, same = pair.same, createdAt = now()))

    override suspend fun setSame(id: Long, same: Boolean) = dao.setSame(id, same)
    override suspend fun setScore(id: Long, score: Float) = dao.setScore(id, score)
    override suspend fun clear() = dao.clear()
}

// --- The limit, as the Meaning lab sets it ---

internal val Context.meaningSettings by preferencesDataStore(name = "meaning")
private val LIMIT_KEY = floatPreferencesKey("limit")

class DataStoreLimitStore(private val context: Context) : LimitStore {
    override val limit: Flow<Float> = context.meaningSettings.data.map { it[LIMIT_KEY] ?: DEFAULT_LIMIT }

    override suspend fun set(limit: Float) {
        context.meaningSettings.edit { it[LIMIT_KEY] = limit }
    }
}
