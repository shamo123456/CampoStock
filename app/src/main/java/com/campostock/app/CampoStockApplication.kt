package com.campostock.app

import android.app.Application
import com.campostock.network.SupabaseAuthRepository
import com.campostock.security.EncryptedSessionStore
import okhttp3.CertificatePinner
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class CampoStockApplication : Application() {
    internal val authentication by lazy { configureAuthentication() }

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@CampoStockApplication)
            modules(campoStockModule)
        }
    }

    private fun configureAuthentication(): AuthenticationSetup {
        val url = BuildConfig.SUPABASE_URL.trim()
        val key = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
        val pins = BuildConfig.SUPABASE_CERTIFICATE_PINS.trim()
        if (url.isEmpty() && key.isEmpty() && pins.isEmpty()) return AuthenticationSetup.Demo

        val endpoint = url.toHttpUrlOrNull()
        if (
            endpoint == null ||
            !endpoint.isHttps ||
            endpoint.encodedPath != "/" ||
            endpoint.username.isNotEmpty() ||
            endpoint.password.isNotEmpty() ||
            endpoint.query != null ||
            endpoint.fragment != null ||
            !key.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))
        ) {
            return AuthenticationSetup.Misconfigured
        }

        val certificatePinner = if (pins.isEmpty()) {
            CertificatePinner.DEFAULT
        } else {
            val values = pins.split(',').map(String::trim)
            if (values.any { !it.matches(Regex("sha256/[A-Za-z0-9+/]{43}=")) }) {
                return AuthenticationSetup.Misconfigured
            }
            CertificatePinner.Builder().add(endpoint.host, *values.toTypedArray()).build()
        }

        val projectUrl = endpoint.toString()
        return AuthenticationSetup.Connected(
            projectUrl,
            SupabaseAuthRepository(
                baseUrl = endpoint,
                publishableKey = key,
                sessionStore = EncryptedSessionStore(applicationContext, projectUrl),
                certificatePinner = certificatePinner
            )
        )
    }
}

internal sealed interface AuthenticationSetup {
    data object Demo : AuthenticationSetup
    data object Misconfigured : AuthenticationSetup
    data class Connected(val projectUrl: String, val repository: SupabaseAuthRepository) :
        AuthenticationSetup
}
