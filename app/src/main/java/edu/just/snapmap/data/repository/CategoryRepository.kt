package edu.just.snapmap.data.repository

import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.core.util.onSuccess
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.dto.CategoryDto
import edu.just.snapmap.data.remote.dto.toDomain
import edu.just.snapmap.domain.model.Category
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface CategoryRepository {
    suspend fun categories(forceRefresh: Boolean = false): AppResult<List<Category>>
}

class SupabaseCategoryRepository(private val gateway: SupabaseGateway) : CategoryRepository {
    private val mutex = Mutex()
    private var cache: List<Category>? = null

    override suspend fun categories(forceRefresh: Boolean): AppResult<List<Category>> = mutex.withLock {
        cache?.takeIf { !forceRefresh }?.let { return AppResult.Success(it) }
        gateway.call {
            from("categories")
                .select { order("sort_order", Order.ASCENDING) }
                .decodeList<CategoryDto>()
                .map { it.toDomain() }
        }.onSuccess { cache = it }
    }
}
