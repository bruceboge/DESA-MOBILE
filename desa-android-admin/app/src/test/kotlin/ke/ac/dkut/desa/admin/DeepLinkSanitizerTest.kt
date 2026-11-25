package ke.ac.dkut.desa.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkSanitizerTest {

    @Test
    fun `parses valid internal admin destinations and allowed groups`() {
        val meetings = DeepLinkSanitizer.parse("desaadmin://admin/meetings")
        assertEquals(AdminDestination.MEETINGS, meetings?.destination)

        val gala = DeepLinkSanitizer.parse("desaadmin://admin/records?group=gala")
        assertEquals(AdminDestination.RECORDS, gala?.destination)
        assertEquals("gala", gala?.recordGroup)
    }

    @Test
    fun `rejects untrusted hosts, unknown paths, and invalid record groups`() {
        assertNull(DeepLinkSanitizer.parse("https://evil.example/admin/records"))
        assertNull(DeepLinkSanitizer.parse("desaadmin://other/meetings"))
        assertNull(DeepLinkSanitizer.parse("desaadmin://admin/unknown"))

        val injectedGroup = DeepLinkSanitizer.parse("desaadmin://admin/records?group=sql_drop&token=leak")
        assertEquals(AdminDestination.RECORDS, injectedGroup?.destination)
        assertNull(injectedGroup?.recordGroup)
    }
}
