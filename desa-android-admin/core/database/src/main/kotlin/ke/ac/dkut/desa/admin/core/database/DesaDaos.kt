package ke.ac.dkut.desa.admin.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedRecordDao {
    @Query("SELECT * FROM cached_records WHERE recordGroup = :group ORDER BY updatedAt DESC")
    fun observeGroup(group: String): Flow<List<CachedRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedRecordEntity>)

    @Query("DELETE FROM cached_records WHERE recordGroup = :group")
    suspend fun clearGroup(group: String)

    @Query("DELETE FROM cached_records")
    suspend fun clearAll()
}

@Dao
interface CachedMeetingDao {
    @Query("SELECT * FROM cached_meetings ORDER BY sessionDate DESC")
    fun observeAll(): Flow<List<CachedMeetingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedMeetingEntity>)

    @Query("DELETE FROM cached_meetings")
    suspend fun clearAll()
}

@Dao
interface ContentDraftDao {
    @Query("SELECT * FROM content_drafts WHERE draftId = :draftId LIMIT 1")
    fun observeDraft(draftId: String): Flow<ContentDraftEntity?>

    @Query("SELECT * FROM content_drafts ORDER BY updatedAtEpochMs DESC")
    fun observeAllDrafts(): Flow<List<ContentDraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: ContentDraftEntity)

    @Query("DELETE FROM content_drafts WHERE draftId = :draftId")
    suspend fun deleteDraft(draftId: String)

    @Query("DELETE FROM content_drafts")
    suspend fun clearAll()
}

@Dao
interface PendingMutationDao {
    @Query("SELECT * FROM pending_mutations ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<PendingMutationEntity>>

    @Query("SELECT * FROM pending_mutations WHERE status = 'PENDING' ORDER BY createdAtEpochMs ASC")
    suspend fun getPending(): List<PendingMutationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingMutationEntity)

    @Query(
        "UPDATE pending_mutations SET status = :status, lastError = :lastError, attemptCount = attemptCount + 1 WHERE idempotencyKey = :key"
    )
    suspend fun markStatus(key: String, status: String, lastError: String?)

    @Query("DELETE FROM pending_mutations WHERE idempotencyKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM pending_mutations")
    suspend fun clearAll()
}
