package edu.just.snapmap.data.remote

import edu.just.snapmap.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.json.Json

object SupabaseConfig {
    const val PHOTOS_BUCKET = "photos"
    const val AVATARS_BUCKET = "avatars"

    val url: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    val isConfigured: Boolean = url.startsWith("https://") && publishableKey.isNotBlank()
}

fun createSnapmapSupabaseClient(): SupabaseClient? {
    if (!SupabaseConfig.isConfigured) return null
    return createSupabaseClient(
        supabaseUrl = SupabaseConfig.url,
        supabaseKey = SupabaseConfig.publishableKey,
    ) {
        defaultSerializer = KotlinXSerializer(
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            },
        )
        install(Auth)
        install(Postgrest)
        install(Storage)
    }
}
