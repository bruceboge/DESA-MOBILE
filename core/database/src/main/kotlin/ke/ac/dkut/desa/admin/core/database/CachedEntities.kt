package ke.ac.dkut.desa.admin.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_records")
data class CachedRecordEntity(
    @PrimaryKey val id: String,
    val recordGroup: String,
    val recordType: String,
    val summaryTitle: String,
    val summarySubtitle: String,
    val status: String?,
    val updatedAt: String,
    val createdAt: String,
    val trashedAt: String?,
    val fieldsJson: String,
    val cachedAtEpochMs: Long
)

@Entity(tableName = "cached_meetings")
data class CachedMeetingEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sessionDate: String,
    val opensAt: String,
    val closesAt: String,
    val location: String,
    val description: String,
    val status: String,
    val effectiveState: String,
    val createdAt: String,
    val updatedAt: String,
    val cachedAtEpochMs: Long
)

@Entity(tableName = "content_drafts")
data class ContentDraftEntity(
    @PrimaryKey val draftId: String,
    val draftType: String, // "news" or "gallery"
    val title: String,
    val categoryOrType: String,
    val department: String,
    val location: String,
    val eventDate: String,
    val excerpt: String,
    val contentOrDescription: String,
    val localImageUri: String?,
    val uploadedImageUrl: String?,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "pending_mutations")
data class PendingMutationEntity(
    @PrimaryKey val idempotencyKey: String,
    val operationType: String, // "createNews" | "createGalleryPhoto" | "createMeeting"
    val payloadJson: String,
    val status: String, // "PENDING" | "CONFLICT" | "FAILED"
    val lastError: String?,
    val createdAtEpochMs: Long,
    val attemptCount: Int
)
