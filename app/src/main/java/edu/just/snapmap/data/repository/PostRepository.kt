package edu.just.snapmap.data.repository

import edu.just.snapmap.core.image.CompressedImage
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.remote.SupabaseConfig
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.dto.PostDto
import edu.just.snapmap.data.remote.dto.toDomain
import edu.just.snapmap.domain.model.Post
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface PostRepository {
    suspend fun postsForPoi(poiId: String, forceRefresh: Boolean = false): AppResult<List<Post>>

    suspend fun postsByUser(userId: String): AppResult<List<Post>>

    suspend fun createPost(
        poiId: String,
        caption: String?,
        photos: List<CompressedImage>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): AppResult<String>
}

class SupabasePostRepository(
    private val gateway: SupabaseGateway,
    private val events: ContentEvents = ContentEvents(),
) : PostRepository {

    private val mutex = Mutex()
    private val cache = object : LinkedHashMap<String, List<Post>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Post>>) = size > MAX_CACHED_POIS
    }

    override suspend fun postsForPoi(poiId: String, forceRefresh: Boolean): AppResult<List<Post>> {
        if (!forceRefresh) mutex.withLock { cache[poiId] }?.let { return AppResult.Success(it) }
        val result = gateway.call {
            postgrest.from("posts")
                .select(Columns.raw(POST_COLUMNS)) {
                    filter { eq("poi_id", poiId) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<PostDto>()
                .map { it.toDomain() }
        }
        if (result is AppResult.Success) mutex.withLock { cache[poiId] = result.data }
        return result
    }

    override suspend fun postsByUser(userId: String): AppResult<List<Post>> = gateway.call {
        postgrest.from("posts")
            .select(Columns.raw("$POST_COLUMNS,poi:pois(id,title)")) {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
            }
            .decodeList<PostDto>()
            .map { it.toDomain() }
    }

    override suspend fun createPost(
        poiId: String,
        caption: String?,
        photos: List<CompressedImage>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): AppResult<String> {
        val userId = gateway.client?.auth?.currentUserOrNull()?.id ?: return AppResult.Failure(AppError.SessionExpired)
        val uploaded = mutableListOf<String>()
        val result = gateway.call {
            val bucket = storage.from(SupabaseConfig.PHOTOS_BUCKET)
            try {
                onProgress(0, photos.size)
                val described = photos.mapIndexed { index, photo ->
                    val path = "$userId/${UUID.randomUUID()}.jpg"
                    bucket.upload(path, photo.bytes) { contentType = ContentType.Image.JPEG }
                    uploaded += path
                    onProgress(index + 1, photos.size)
                    buildJsonObject {
                        put("path", path)
                        put("width", photo.width)
                        put("height", photo.height)
                    }
                }
                postgrest.rpc(
                    "create_post",
                    buildJsonObject {
                        put("p_poi_id", poiId)
                        put("p_caption", caption?.trim()?.takeIf { it.isNotEmpty() })
                        put("p_photos", JsonArray(described))
                    },
                ).decodeAs<String>()
            } catch (e: Exception) {
                if (uploaded.isNotEmpty()) runCatching { withContext(NonCancellable) { bucket.delete(uploaded) } }
                throw e
            }
        }
        if (result is AppResult.Success) {
            mutex.withLock { cache.remove(poiId) }
            events.emit(ContentEvent.PostCreated(poiId))
        }
        return result
    }

    private companion object {
        const val MAX_CACHED_POIS = 20
        const val POST_COLUMNS =
            "id,poi_id,user_id,caption,created_at," +
                "author:profiles(display_name,avatar_path)," +
                "photos(id,storage_path,width,height,position)"
    }
}
