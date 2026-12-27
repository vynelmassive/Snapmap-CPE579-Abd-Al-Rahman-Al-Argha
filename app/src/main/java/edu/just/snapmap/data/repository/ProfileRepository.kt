package edu.just.snapmap.data.repository

import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.core.util.map
import edu.just.snapmap.data.remote.SupabaseConfig
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.dto.ProfileDto
import edu.just.snapmap.data.remote.dto.toDomain
import edu.just.snapmap.domain.model.Profile
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType

interface ProfileRepository {
    suspend fun profile(userId: String): AppResult<Profile>

    suspend fun updateProfile(userId: String, displayName: String, bio: String?, avatarJpeg: ByteArray?): AppResult<Profile>
}

class SupabaseProfileRepository(private val gateway: SupabaseGateway) : ProfileRepository {

    override suspend fun profile(userId: String): AppResult<Profile> = gateway.call {
        fetch(userId)
    }.map { it.toDomain() }

    override suspend fun updateProfile(
        userId: String,
        displayName: String,
        bio: String?,
        avatarJpeg: ByteArray?,
    ): AppResult<Profile> = gateway.call {
        val oldAvatar = if (avatarJpeg != null) fetch(userId).avatarPath else null
        val newAvatar = avatarJpeg?.let { bytes ->
            val path = "$userId/avatar-${System.currentTimeMillis()}.jpg"
            storage.from(SupabaseConfig.AVATARS_BUCKET).upload(path, bytes) { contentType = ContentType.Image.JPEG }
            path
        }
        try {
            from("profiles").update({
                set("display_name", displayName.trim())
                set("bio", bio?.trim()?.takeIf { it.isNotEmpty() })
                if (newAvatar != null) set("avatar_path", newAvatar)
            }) { filter { eq("id", userId) } }
        } catch (e: Exception) {
            newAvatar?.let { runCatching { storage.from(SupabaseConfig.AVATARS_BUCKET).delete(it) } }
            throw e
        }
        if (newAvatar != null && oldAvatar != null) {
            runCatching { storage.from(SupabaseConfig.AVATARS_BUCKET).delete(oldAvatar) }
        }
        fetch(userId)
    }.map { it.toDomain() }

    private suspend fun io.github.jan.supabase.SupabaseClient.fetch(userId: String): ProfileDto =
        from("profiles").select { filter { eq("id", userId) } }.decodeSingle()
}
