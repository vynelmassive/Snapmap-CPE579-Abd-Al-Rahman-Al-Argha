package edu.just.snapmap.di

import android.content.Context
import edu.just.snapmap.core.location.AndroidLocationProvider
import edu.just.snapmap.core.location.LocationProvider
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.createSnapmapSupabaseClient
import edu.just.snapmap.data.repository.AuthRepository
import edu.just.snapmap.data.repository.CategoryRepository
import edu.just.snapmap.data.repository.ContentEvents
import edu.just.snapmap.data.repository.ReportRepository
import edu.just.snapmap.data.repository.SupabaseReportRepository
import edu.just.snapmap.data.repository.SupabaseAuthRepository
import edu.just.snapmap.data.repository.PoiRepository
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.data.repository.ProfileRepository
import edu.just.snapmap.data.repository.SupabaseProfileRepository
import edu.just.snapmap.data.repository.SupabaseCategoryRepository
import edu.just.snapmap.data.repository.SupabasePoiRepository
import edu.just.snapmap.data.repository.SupabasePostRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val gateway = SupabaseGateway(createSnapmapSupabaseClient())

    val authRepository: AuthRepository = SupabaseAuthRepository(gateway, appScope)

    val contentEvents = ContentEvents()

    val categoryRepository: CategoryRepository = SupabaseCategoryRepository(gateway)
    val poiRepository: PoiRepository = SupabasePoiRepository(gateway, contentEvents)
    val postRepository: PostRepository = SupabasePostRepository(gateway, contentEvents)
    val profileRepository: ProfileRepository = SupabaseProfileRepository(gateway)
    val reportRepository: ReportRepository = SupabaseReportRepository(gateway)

    val locationProvider: LocationProvider = AndroidLocationProvider(appContext)
}
