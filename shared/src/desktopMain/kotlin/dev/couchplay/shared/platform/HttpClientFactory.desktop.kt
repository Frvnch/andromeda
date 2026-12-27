package dev.couchplay.shared.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit

actual fun createPlatformHttpClient(allowRedirects: Boolean): HttpClient = HttpClient(OkHttp) {
    followRedirects = allowRedirects
    engine {
        config {
            dns(ResilientDohDns)
            followRedirects(allowRedirects)
            followSslRedirects(allowRedirects)
            connectTimeout(8, TimeUnit.SECONDS)
            readTimeout(15, TimeUnit.SECONDS)
            retryOnConnectionFailure(true)
        }
    }
}
