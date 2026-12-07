package dev.couchplay.shared.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit

actual fun createPlatformHttpClient(): HttpClient = HttpClient(OkHttp) {
    followRedirects = true
    engine {
        config {
            dns(ResilientDohDns)
            followRedirects(true)
            followSslRedirects(true)
            connectTimeout(8, TimeUnit.SECONDS)
            readTimeout(15, TimeUnit.SECONDS)
            retryOnConnectionFailure(true)
        }
    }
}
