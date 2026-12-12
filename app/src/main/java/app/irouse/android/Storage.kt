package app.irouse.android

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WakeDao {
    @Query("SELECT * FROM WakeAlarm ORDER BY hour, minute, id")
    fun watchAlarms(): Flow<List<WakeAlarm>>

    @Query("SELECT * FROM WakeAlarm ORDER BY id")
    suspend fun alarms(): List<WakeAlarm>

    @Query("SELECT * FROM WakeAlarm WHERE id = :id")
    suspend fun alarm(id: Long): WakeAlarm?

    @Insert suspend fun insert(alarm: WakeAlarm): Long
    @Update suspend fun update(alarm: WakeAlarm)
    @Delete suspend fun delete(alarm: WakeAlarm)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRun(run: WakeRun): Long
    @Update suspend fun updateRun(run: WakeRun)

    @Query("SELECT * FROM WakeRun WHERE id = :id")
    suspend fun run(id: String): WakeRun?

    @Query("SELECT * FROM WakeRun WHERE phase = 'RINGING' ORDER BY dueAt, id LIMIT 1")
    fun watchRinging(): Flow<WakeRun?>

    @Query("SELECT * FROM WakeRun WHERE phase = 'RINGING' ORDER BY dueAt, id LIMIT 1")
    suspend fun ringing(): WakeRun?

    @Query("SELECT * FROM WakeRun WHERE phase = 'QUEUED' ORDER BY dueAt, id LIMIT 1")
    suspend fun queued(): WakeRun?

    @Query("SELECT * FROM WakeRun WHERE phase IN ('CHECK_WAIT', 'CHECK_OPEN', 'SNOOZED')")
    suspend fun delayed(): List<WakeRun>

    @Query("SELECT * FROM WakeRun WHERE phase = 'CHECK_OPEN' ORDER BY actionAt LIMIT 1")
    fun watchCheck(): Flow<WakeRun?>

    @Query("SELECT * FROM WakeRun WHERE phase = 'SNOOZED' ORDER BY actionAt, id LIMIT 1")
    fun watchSnooze(): Flow<WakeRun?>

    @Query("SELECT * FROM WakeRun WHERE completedAt > 0 AND completedAt >= :since ORDER BY completedAt DESC")
    fun history(since: Long = 0): Flow<List<WakeRun>>
}

@Database(entities = [WakeAlarm::class, WakeRun::class], version = 1)
abstract class WakeDatabase : RoomDatabase() {
    abstract fun dao(): WakeDao
}

@Dao
interface PersonalDao {
    @Query("SELECT * FROM AlarmLabel")
    fun labels(): Flow<List<AlarmLabel>>

    @Query("SELECT text FROM AlarmLabel WHERE id = :id")
    suspend fun label(id: Long): String?

    @Upsert suspend fun putLabel(label: AlarmLabel)
    @Query("DELETE FROM AlarmLabel WHERE id = :id")
    suspend fun removeLabel(id: Long)

    @Query("SELECT * FROM ImportedTone ORDER BY name COLLATE NOCASE")
    fun tones(): Flow<List<ImportedTone>>

    @Insert suspend fun addTone(tone: ImportedTone)

    @Query("SELECT * FROM FocusTask ORDER BY done, rank, id")
    fun watchTasks(): Flow<List<FocusTask>>

    @Query("SELECT * FROM FocusTask WHERE done = 0 ORDER BY rank, id")
    suspend fun openTasks(): List<FocusTask>

    @Query("SELECT * FROM FocusTask WHERE id = :id")
    suspend fun task(id: Long): FocusTask?

    @Query("SELECT COALESCE(MAX(rank), 0) FROM FocusTask")
    suspend fun lastRank(): Long

    @Insert suspend fun addTask(task: FocusTask): Long
    @Update suspend fun updateTask(task: FocusTask)
    @Delete suspend fun deleteTask(task: FocusTask)

    @Query("SELECT * FROM FocusSession WHERE row = 0")
    suspend fun focus(): FocusSession?

    @Query("SELECT * FROM FocusSession WHERE row = 0")
    fun watchFocus(): Flow<FocusSession?>

    @Upsert suspend fun putFocus(focus: FocusSession)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFocusLog(log: FocusLog)

    @Query("SELECT * FROM FocusLog WHERE endedAt >= :since ORDER BY endedAt DESC")
    fun focusHistory(since: Long = 0): Flow<List<FocusLog>>
}

@Database(
    entities = [AlarmLabel::class, ImportedTone::class, FocusTask::class, FocusSession::class, FocusLog::class],
    version = 1,
)
abstract class PersonalDatabase : RoomDatabase() {
    abstract fun dao(): PersonalDao
}
