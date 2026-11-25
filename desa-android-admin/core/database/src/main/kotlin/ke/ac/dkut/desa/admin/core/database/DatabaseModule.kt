package ke.ac.dkut.desa.admin.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDesaDatabase(
        @ApplicationContext context: Context
    ): DesaDatabase = Room.databaseBuilder(
        context,
        DesaDatabase::class.java,
        "desa_admin_cache.db"
    )
        .fallbackToDestructiveMigration()
        .build()

    @Provides
    fun provideCachedRecordDao(db: DesaDatabase): CachedRecordDao = db.cachedRecordDao()

    @Provides
    fun provideCachedMeetingDao(db: DesaDatabase): CachedMeetingDao = db.cachedMeetingDao()

    @Provides
    fun provideContentDraftDao(db: DesaDatabase): ContentDraftDao = db.contentDraftDao()

    @Provides
    fun providePendingMutationDao(db: DesaDatabase): PendingMutationDao = db.pendingMutationDao()
}
