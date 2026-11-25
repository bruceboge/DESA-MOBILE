package ke.ac.dkut.desa.admin

import android.net.Uri

enum class AdminDestination(val route: String, val label: String) {
    DASHBOARD("dashboard", "Overview"),
    MEETINGS("meetings", "Meetings"),
    RECORDS("records", "Records"),
    CONTENT("content", "Content"),
    SETTINGS("settings", "Settings")
}

data class SanitizedDeepLink(
    val destination: AdminDestination,
    val recordGroup: String? = null
)

object DeepLinkSanitizer {
    private val ALLOWED_RECORD_GROUPS = setOf(
        "members",
        "registrations",
        "contacts",
        "gala",
        "attendance",
        "articles",
        "news",
        "gallery",
        "meetings",
        "trash"
    )

    /**
     * Parses only verified desaadmin://admin/<destination> links and drops unknown paths or token parameters.
     */
    fun parse(uriString: String?): SanitizedDeepLink? {
        if (uriString.isNullOrBlank() || uriString.length > 256) return null
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme != "desaadmin" || uri.host != "admin") return null

        val segment = uri.pathSegments.firstOrNull()?.lowercase() ?: return null
        return when (segment) {
            "dashboard" -> SanitizedDeepLink(AdminDestination.DASHBOARD)
            "meetings" -> SanitizedDeepLink(AdminDestination.MEETINGS)
            "content" -> SanitizedDeepLink(AdminDestination.CONTENT)
            "settings" -> SanitizedDeepLink(AdminDestination.SETTINGS)
            "records" -> {
                val rawGroup = uri.getQueryParameter("group")?.lowercase()
                val safeGroup = if (rawGroup in ALLOWED_RECORD_GROUPS) rawGroup else null
                SanitizedDeepLink(AdminDestination.RECORDS, recordGroup = safeGroup)
            }

            else -> null
        }
    }
}
