package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.isem.thirtyonedaysofandroidai.domain.ChunkSizeStore
import com.isem.thirtyonedaysofandroidai.domain.ChunkStore
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_CHUNK_SIZE
import com.isem.thirtyonedaysofandroidai.domain.IndexResult
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.ProbeStore
import com.isem.thirtyonedaysofandroidai.domain.SearchProbe
import com.isem.thirtyonedaysofandroidai.domain.StoredChunk
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.toBytes
import com.isem.thirtyonedaysofandroidai.domain.toFloats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

// The search index lives in its own database (index.db): it is a copy that can always be rebuilt
// from the notes. The test questions point at notes, so they live in notes.db and survive a rebuild.

const val SEARCH_TAG = "Search"

// --- The index, in its own file ---

@Entity(tableName = "chunks", indices = [Index("noteId")])
class ChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val text: String,
    val vector: ByteArray,
    val modelId: String,
)

@Dao
interface ChunkDao {
    @Insert suspend fun insert(chunks: List<ChunkEntity>)
    @Query("DELETE FROM chunks WHERE noteId = :noteId") suspend fun deleteNote(noteId: Long)
    @Query("DELETE FROM chunks WHERE modelId != :modelId") suspend fun deleteOtherModels(modelId: String)
    @Query("SELECT DISTINCT noteId FROM chunks") suspend fun indexedNotes(): List<Long>
    @Query("SELECT * FROM chunks") suspend fun all(): List<ChunkEntity>
    @Query("DELETE FROM chunks") suspend fun clear()
    @Query("SELECT COUNT(*) FROM chunks") fun count(): Flow<Int>

    @Transaction
    suspend fun replace(noteId: Long, chunks: List<ChunkEntity>) {
        deleteNote(noteId)
        insert(chunks)
    }
}

/** Its own file: the index is a copy that can always be rebuilt from the notes, so a new schema drops it. */
@Database(entities = [ChunkEntity::class], version = 1, exportSchema = false)
abstract class IndexDb : RoomDatabase() {
    abstract fun chunks(): ChunkDao
}

fun openIndexDb(context: Context): IndexDb =
    Room.databaseBuilder(context, IndexDb::class.java, "index.db").fallbackToDestructiveMigration(true).build()

class RoomChunkStore(private val dao: ChunkDao) : ChunkStore {
    override suspend fun replace(noteId: Long, chunks: List<StoredChunk>) =
        dao.replace(noteId, chunks.map { ChunkEntity(noteId = it.noteId, text = it.text, vector = it.vector.toBytes(), modelId = it.modelId) })

    override suspend fun deleteOtherModels(modelId: String) = dao.deleteOtherModels(modelId)
    override suspend fun indexedNotes() = dao.indexedNotes()
    override suspend fun all() = dao.all().map { StoredChunk(it.noteId, it.text, it.vector.toFloats(), it.modelId) }
    override suspend fun clear() = dao.clear()
    override fun count(): Flow<Int> = dao.count()
}

// --- The test questions, in the notes database ---

@Entity(tableName = "probes")
data class ProbeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val question: String,
    val noteId: Long,
    val createdAt: Long,
)

@Dao
interface ProbeDao {
    @Insert suspend fun insert(probe: ProbeEntity): Long
    @Query("SELECT * FROM probes ORDER BY id") fun all(): Flow<List<ProbeEntity>>
    @Query("DELETE FROM probes WHERE id = :id") suspend fun delete(id: Long)
}

/** Version 3 adds the test questions; the notes and the Meaning lab pairs stay. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `probes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`question` TEXT NOT NULL, `noteId` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
    }
}

class RoomProbeStore(private val dao: ProbeDao, private val now: () -> Long = System::currentTimeMillis) : ProbeStore {
    override fun all(): Flow<List<SearchProbe>> = dao.all().map { list -> list.map { SearchProbe(it.id, it.question, it.noteId) } }
    override suspend fun add(question: String, noteId: Long): Long =
        dao.insert(ProbeEntity(question = question, noteId = noteId, createdAt = now()))
    override suspend fun delete(id: Long) = dao.delete(id)
}

// --- The chunk size, next to the Meaning lab's limit ---

private val CHUNK_SIZE_KEY = intPreferencesKey("chunk_size")

class DataStoreChunkSizeStore(private val context: Context) : ChunkSizeStore {
    override val size: Flow<Int> = context.meaningSettings.data.map { it[CHUNK_SIZE_KEY] ?: DEFAULT_CHUNK_SIZE }

    override suspend fun set(size: Int) {
        context.meaningSettings.edit { it[CHUNK_SIZE_KEY] = size }
    }
}

// --- Building the index in the background ---

private const val INDEX_WORK = "index"
private const val REBUILD = "rebuild"

/**
 * Runs even when no screen is open. Without the model file it does nothing and succeeds: the next
 * save or the Search screen tries again. A model it loaded itself is closed afterwards, so it doesn't
 * stay in memory in the background.
 */
class IndexWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val index: NoteIndex by inject()
    private val embedder: TextEmbedder by inject()

    override suspend fun doWork(): Result {
        val rebuild = inputData.getBoolean(REBUILD, false)
        val wasLoaded = embedder.isLoaded
        val start = System.currentTimeMillis()
        return try {
            when (val result = if (rebuild) index.rebuild() else index.catchUp()) {
                IndexResult.NoModel -> Log.d(SEARCH_TAG, "Index: no model file, nothing to do")
                is IndexResult.Done -> Log.d(
                    SEARCH_TAG,
                    "${if (rebuild) "Rebuilt" else "Indexed"} ${result.added} notes in ${System.currentTimeMillis() - start} ms",
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(SEARCH_TAG, "Index failed: ${e.javaClass.simpleName}: ${e.message}")
            Result.failure()
        } finally {
            if (!wasLoaded) embedder.close()
        }
    }
}

/** The course's indexSoon: one unique chain, so runs never overlap and none is lost. */
class WorkManagerIndexScheduler(private val context: Context) : IndexScheduler {
    override fun indexSoon(rebuild: Boolean) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            INDEX_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<IndexWorker>().setInputData(workDataOf(REBUILD to rebuild)).build(),
        )
    }

    override val isIndexing: Flow<Boolean> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(INDEX_WORK)
            .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)
}
