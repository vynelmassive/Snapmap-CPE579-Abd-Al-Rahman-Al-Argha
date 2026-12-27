package edu.just.snapmap.data.repository

import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.dto.PoiRowDto
import edu.just.snapmap.data.remote.dto.toDomain
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Poi
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface PoiRepository {
    suspend fun poisInBounds(bounds: MapBounds, categoryId: Int? = null): AppResult<List<Poi>>

    suspend fun nearbyPois(
        origin: GeoPoint,
        categoryId: Int? = null,
        radiusMeters: Double = DEFAULT_RADIUS_M,
    ): AppResult<List<Poi>>

    suspend fun searchPois(query: String, categoryId: Int? = null, origin: GeoPoint? = null): AppResult<List<Poi>>

    fun cachedPoi(id: String): Poi?

    suspend fun poiById(id: String): AppResult<Poi>

    suspend fun createPoi(title: String, description: String?, categoryId: Int, location: GeoPoint): AppResult<String>

    companion object {
        const val DEFAULT_RADIUS_M = 25_000.0
    }
}

class SupabasePoiRepository(
    private val gateway: SupabaseGateway,
    private val events: ContentEvents = ContentEvents(),
) : PoiRepository {

    private val seen = object : LinkedHashMap<String, Poi>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Poi>) = size > MAX_REMEMBERED
    }

    override fun cachedPoi(id: String): Poi? = synchronized(seen) { seen[id] }

    private fun List<Poi>.remembered(): List<Poi> = also { list -> synchronized(seen) { list.forEach { seen[it.id] = it } } }

    override suspend fun poisInBounds(bounds: MapBounds, categoryId: Int?) = gateway.call {
        postgrest.rpc(
            "get_pois_with_coords",
            buildJsonObject {
                put("min_lat", bounds.south)
                put("min_lng", bounds.west)
                put("max_lat", bounds.north)
                put("max_lng", bounds.east)
                categoryId?.let { put("p_category_id", it) }
            },
        ).decodeList<PoiRowDto>().map { it.toDomain() }.remembered()
    }

    override suspend fun nearbyPois(origin: GeoPoint, categoryId: Int?, radiusMeters: Double) = gateway.call {
        postgrest.rpc(
            "nearby_pois",
            buildJsonObject {
                put("user_lat", origin.lat)
                put("user_lng", origin.lng)
                put("radius_m", radiusMeters)
                categoryId?.let { put("p_category_id", it) }
            },
        ).decodeList<PoiRowDto>().map { it.toDomain() }.remembered()
    }

    override suspend fun searchPois(query: String, categoryId: Int?, origin: GeoPoint?) = gateway.call {
        postgrest.rpc(
            "search_pois_by_title",
            buildJsonObject {
                put("search_query", query.trim())
                categoryId?.let { put("p_category_id", it) }
                origin?.let {
                    put("user_lat", it.lat)
                    put("user_lng", it.lng)
                }
            },
        ).decodeList<PoiRowDto>().map { it.toDomain() }.remembered()
    }

    override suspend fun poiById(id: String): AppResult<Poi> {
        val result = gateway.call {
            postgrest.from("poi_summaries")
                .select(Columns.raw(SUMMARY_COLUMNS)) { filter { eq("id", id) } }
                .decodeSingleOrNull<PoiRowDto>()
        }
        return when (result) {
            is AppResult.Success -> result.data?.let { AppResult.Success(listOf(it.toDomain()).remembered().first()) }
                ?: AppResult.Failure(AppError.NotFound)
            is AppResult.Failure -> result
        }
    }

    override suspend fun createPoi(title: String, description: String?, categoryId: Int, location: GeoPoint) = gateway.call {
        postgrest.rpc(
            "create_poi",
            buildJsonObject {
                put("p_title", title.trim())
                put("p_description", description?.trim()?.takeIf { it.isNotEmpty() })
                put("p_category_id", categoryId)
                put("p_lat", location.lat)
                put("p_lng", location.lng)
            },
        ).decodeAs<String>()
    }.also { if (it is AppResult.Success) events.emit(ContentEvent.PoiCreated(it.data)) }

    private companion object {
        const val MAX_REMEMBERED = 500

        const val SUMMARY_COLUMNS =
            "id,title,description,category_id,category_name,lat,lng,created_by,creator_name,photo_count,cover_path,created_at"
    }
}
