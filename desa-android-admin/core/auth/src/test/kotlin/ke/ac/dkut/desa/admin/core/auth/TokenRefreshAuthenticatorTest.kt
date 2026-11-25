package ke.ac.dkut.desa.admin.core.auth

import ke.ac.dkut.desa.admin.core.model.AdminProfile
import ke.ac.dkut.desa.admin.core.model.TokenPairDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryTokenStore(initial: StoredSession? = null) : TokenStore {
    private var session: StoredSession? = initial
    var cleared = false

    override fun readSession(): StoredSession? = session

    override fun saveTokenPair(tokenPair: TokenPairDto) {
        session = StoredSession(
            accessToken = tokenPair.accessToken,
            refreshToken = tokenPair.refreshToken,
            adminEmail = tokenPair.admin.email,
            adminUserId = tokenPair.admin.userId,
            absoluteExpiresAt = tokenPair.absoluteExpiresAt,
            idleTimeoutSeconds = tokenPair.idleTimeoutSeconds,
            lastUpdatedEpochMs = System.currentTimeMillis()
        )
    }

    override fun touchActivity(nowEpochMs: Long) {
        session = session?.copy(lastUpdatedEpochMs = nowEpochMs)
    }

    override fun clear() {
        cleared = true
        session = null
    }
}

class TokenRefreshAuthenticatorTest {

    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `rotates refresh token on 401 and retries request with new bearer token`() {
        val store = InMemoryTokenStore(
            StoredSession(
                accessToken = "old-access",
                refreshToken = "old-refresh",
                adminEmail = "admin@dkut.ac.ke",
                adminUserId = "uid-1",
                absoluteExpiresAt = "2026-11-24T20:00:00Z",
                idleTimeoutSeconds = 900,
                lastUpdatedEpochMs = 1L
            )
        )
        val bus = AuthEventBus()
        val refreshClient = OkHttpClient()
        val authenticator = TokenRefreshAuthenticator(
            tokenStore = store,
            authEventBus = bus,
            baseUrl = server.url("/").toString(),
            refreshHttpClient = refreshClient,
            json = json
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerAuthInterceptor(store))
            .authenticator(authenticator)
            .build()

        // 1. Original call -> 401
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"ok":false}"""))
        // 2. Refresh call -> 200 new pair
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{
                    "ok": true,
                    "data": {
                        "accessToken": "new-access",
                        "refreshToken": "new-refresh",
                        "tokenType": "Bearer",
                        "expiresInSeconds": 900,
                        "idleTimeoutSeconds": 900,
                        "absoluteExpiresAt": "2026-11-24T20:00:00Z",
                        "admin": { "userId": "uid-1", "email": "admin@dkut.ac.ke" }
                    }
                }"""
            )
        )
        // 3. Retried original call -> 200
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val response = client.newCall(
            Request.Builder().url(server.url("/api/v1/mobile/admin/overview")).build()
        ).execute()

        assertEquals(200, response.code)
        assertEquals("new-access", store.getAccessToken())
        assertEquals("new-refresh", store.getRefreshToken())

        val req1 = server.takeRequest()
        val reqRefresh = server.takeRequest()
        val reqRetry = server.takeRequest()
        assertEquals("Bearer old-access", req1.getHeader("Authorization"))
        assertEquals("/api/v1/mobile/admin/auth/refresh", reqRefresh.path)
        assertEquals("Bearer new-access", reqRetry.getHeader("Authorization"))
    }

    @Test
    fun `purges credentials and emits SessionExpired when refresh fails`() = runTest {
        val store = InMemoryTokenStore(
            StoredSession(
                accessToken = "expired-access",
                refreshToken = "revoked-refresh",
                adminEmail = "admin@dkut.ac.ke",
                adminUserId = "uid-1",
                absoluteExpiresAt = "2026-11-24T20:00:00Z",
                idleTimeoutSeconds = 900,
                lastUpdatedEpochMs = 1L
            )
        )
        val bus = AuthEventBus()
        var captured: AuthEvent? = null
        val job = launch { captured = bus.events.first() }

        val authenticator = TokenRefreshAuthenticator(
            tokenStore = store,
            authEventBus = bus,
            baseUrl = server.url("/").toString(),
            refreshHttpClient = OkHttpClient(),
            json = json
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerAuthInterceptor(store))
            .authenticator(authenticator)
            .build()

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"ok":false,"error":{"code":"SESSION_EXPIRED","message":"Expired"}}"""
            )
        )

        val response = client.newCall(
            Request.Builder().url(server.url("/api/v1/mobile/admin/records")).build()
        ).execute()

        assertEquals(401, response.code)
        assertTrue(store.cleared)
        assertNull(store.readSession())
        job.join()
        assertTrue(captured is AuthEvent.SessionExpired)
    }

    @Test
    fun `does not silently refresh or clear session on 429 rate limit`() {
        val store = InMemoryTokenStore(
            StoredSession(
                accessToken = "valid-access",
                refreshToken = "valid-refresh",
                adminEmail = "admin@dkut.ac.ke",
                adminUserId = "uid-1",
                absoluteExpiresAt = "2026-11-24T20:00:00Z",
                idleTimeoutSeconds = 900,
                lastUpdatedEpochMs = 1L
            )
        )
        val authenticator = TokenRefreshAuthenticator(
            tokenStore = store,
            authEventBus = AuthEventBus(),
            baseUrl = server.url("/").toString(),
            refreshHttpClient = OkHttpClient(),
            json = json
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerAuthInterceptor(store))
            .authenticator(authenticator)
            .build()

        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "60"))
        val response = client.newCall(
            Request.Builder().url(server.url("/api/v1/mobile/admin/auth/login")).build()
        ).execute()

        assertEquals(429, response.code)
        assertEquals("60", response.header("Retry-After"))
        assertEquals("valid-access", store.getAccessToken())
    }
}
