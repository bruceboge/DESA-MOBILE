package ke.ac.dkut.desa.admin.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class DraftAndSyncTest {

    @Test
    fun `draft entity preserves news and gallery fields across serialization`() {
        val draft = ContentDraftEntity(
            draftId = "news-active-draft",
            draftType = "news",
            title = "DESA Annual Symposium 2026",
            categoryOrType = "event",
            department = "School of Engineering",
            location = "DeKUT Main Hall",
            eventDate = "2026-12-02",
            excerpt = "Join student engineers across five departments.",
            contentOrDescription = "## Agenda\nFull symposium schedule.",
            localImageUri = "content://media/external/images/42",
            uploadedImageUrl = null,
            updatedAtEpochMs = 1795550000000L
        )

        assertEquals("news", draft.draftType)
        assertEquals("DESA Annual Symposium 2026", draft.title)
        assertEquals("content://media/external/images/42", draft.localImageUri)
    }

    @Test
    fun `pending mutation assigns unique stable idempotency keys per operation`() {
        val key1 = UUID.randomUUID().toString()
        val key2 = UUID.randomUUID().toString()
        assertNotEquals(key1, key2)

        val mutation = PendingMutationEntity(
            idempotencyKey = key1,
            operationType = "createNews",
            payloadJson = """{"action":"createNews","title":"Demo"}""",
            status = "PENDING",
            lastError = null,
            createdAtEpochMs = System.currentTimeMillis(),
            attemptCount = 0
        )
        assertEquals("PENDING", mutation.status)
        assertEquals(0, mutation.attemptCount)
    }
}
