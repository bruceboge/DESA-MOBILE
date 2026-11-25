package ke.ac.dkut.desa.admin.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedRecordEntity::class,
        CachedMeetingEntity::class,
        ContentDraftEntity::class,
        PendingMutationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DesaDatabase : RoomDatabase() {
    abstract fun cachedRecordDao(): CachedRecordDao
    abstract fun cachedMeetingDao(): CachedMeetingDao
    abstract fun contentDraftDao(): ContentDraftDao
    abstract fun pendingMutationDao(): PendingMutationDao

    suspend fun purgeAllSensitiveCache() {
        cachedRecordDao().clearAll()
        cachedMeetingDao().clearAll()
        contentDraftDao().clearAll()
        pendingMutationDao().clearAll()
    }
}
