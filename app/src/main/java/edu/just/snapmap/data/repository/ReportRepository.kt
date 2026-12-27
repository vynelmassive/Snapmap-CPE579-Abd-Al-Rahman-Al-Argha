package edu.just.snapmap.data.repository

import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.remote.SupabaseGateway
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface ReportTarget {
    data class Place(val poiId: String) : ReportTarget
    data class PostTarget(val postId: String) : ReportTarget
}

interface ReportRepository {
    suspend fun report(target: ReportTarget, reason: String): AppResult<Unit>
}

class SupabaseReportRepository(private val gateway: SupabaseGateway) : ReportRepository {
    override suspend fun report(target: ReportTarget, reason: String): AppResult<Unit> = gateway.call {
        postgrest.from("reports").insert(
            buildJsonObject {
                when (target) {
                    is ReportTarget.Place -> put("poi_id", target.poiId)
                    is ReportTarget.PostTarget -> put("post_id", target.postId)
                }
                put("reason", reason.trim())
            },
        )
        Unit
    }
}
