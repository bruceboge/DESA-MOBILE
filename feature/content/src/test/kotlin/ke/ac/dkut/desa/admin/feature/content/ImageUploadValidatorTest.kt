package ke.ac.dkut.desa.admin.feature.content

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageUploadValidatorTest {

    @Test
    fun `rejects oversized files and unsupported mime types`() {
        assertNotNull(ImageUploadValidator.validateMetadata("image/svg+xml", 1024))
        assertNotNull(ImageUploadValidator.validateMetadata("application/pdf", 1024))
        assertNotNull(
            ImageUploadValidator.validateMetadata(
                "image/jpeg",
                ImageUploadValidator.MAX_UPLOAD_BYTES + 1L
            )
        )
        assertNull(
            ImageUploadValidator.validateMetadata(
                "image/webp",
                ImageUploadValidator.MAX_UPLOAD_BYTES
            )
        )
    }

    @Test
    fun `verifies JPEG PNG and WEBP magic headers`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val webp = "RIFF1234WEBP".toByteArray()

        assertTrue(ImageUploadValidator.hasValidMagicHeader(jpeg, "image/jpeg"))
        assertFalse(ImageUploadValidator.hasValidMagicHeader(jpeg, "image/png"))
        assertTrue(ImageUploadValidator.hasValidMagicHeader(png, "image/png"))
        assertTrue(ImageUploadValidator.hasValidMagicHeader(webp, "image/webp"))
    }
}
