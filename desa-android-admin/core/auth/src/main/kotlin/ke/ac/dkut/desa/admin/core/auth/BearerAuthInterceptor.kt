package ke.ac.dkut.desa.admin.core.auth

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class BearerAuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath

        // Never attach stale bearer tokens to unauthenticated login or refresh requests
        if (path.endsWith("/auth/login") || path.endsWith("/auth/refresh")) {
            return chain.proceed(original)
        }

        val token = tokenStore.getAccessToken()
        val request = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }

        val response = chain.proceed(request)
        if (response.isSuccessful) {
            tokenStore.touchActivity()
        }
        return response
    }
}
