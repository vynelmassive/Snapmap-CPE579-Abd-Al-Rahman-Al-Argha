package edu.just.snapmap.data.remote

import android.util.Log
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException

class SupabaseGateway(val client: SupabaseClient?) {

    val isConfigured: Boolean get() = client != null

    suspend fun <T> call(block: suspend SupabaseClient.() -> T): AppResult<T> {
        val supabase = client ?: return AppResult.Failure(AppError.NotConfigured)
        return try {
            AppResult.Success(supabase.block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Supabase call failed: ${e::class.simpleName}", e)
            AppResult.Failure(e.toAppError())
        }
    }

    private companion object {
        const val TAG = "SupabaseGateway"
    }
}
