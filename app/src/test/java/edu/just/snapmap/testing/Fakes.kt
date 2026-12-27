package edu.just.snapmap.testing

import edu.just.snapmap.core.location.LocationProvider
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.CategoryRepository
import edu.just.snapmap.data.repository.PoiRepository
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.domain.model.Category
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Photo
import edu.just.snapmap.domain.model.Poi
import edu.just.snapmap.domain.model.Post

fun testPoi(id: String, title: String = "Spot $id", categoryId: Int = 1, lat: Double = 0.0, lng: Double = 0.0, distance: Double? = null) = Poi(
    id = id, title = title, description = null, categoryId = categoryId, categoryName = "Nature",
    location = GeoPoint(lat, lng), creatorId = null, creatorName = null, photoCount = 0, coverUrl = null,
    createdAt = null, distanceMeters = distance,
)

class FakePoiRepository : PoiRepository {
    var areaResult: AppResult<List<Poi>> = AppResult.Success(emptyList())
    var nearbyResult: AppResult<List<Poi>> = AppResult.Success(emptyList())
    var searchResult: AppResult<List<Poi>> = AppResult.Success(emptyList())

    val areaCalls = mutableListOf<Pair<MapBounds, Int?>>()
    val nearbyCalls = mutableListOf<Pair<GeoPoint, Int?>>()
    val searchCalls = mutableListOf<Pair<String, Int?>>()

    override suspend fun poisInBounds(bounds: MapBounds, categoryId: Int?) = areaResult.also { areaCalls += bounds to categoryId }
    override suspend fun nearbyPois(origin: GeoPoint, categoryId: Int?, radiusMeters: Double) =
        nearbyResult.also { nearbyCalls += origin to categoryId }
    override suspend fun searchPois(query: String, categoryId: Int?, origin: GeoPoint?) =
        searchResult.also { searchCalls += query to categoryId }

    var cached: Poi? = null
    override fun cachedPoi(id: String) = cached

    var byIdResult: AppResult<Poi> = AppResult.Failure(AppError.NotFound)
    override suspend fun poiById(id: String) = byIdResult

    var createResult: AppResult<String> = AppResult.Success("new-poi")
    data class Create(val title: String, val description: String?, val categoryId: Int, val location: GeoPoint)
    val createCalls = mutableListOf<Create>()
    override suspend fun createPoi(title: String, description: String?, categoryId: Int, location: GeoPoint) =
        createResult.also { createCalls += Create(title, description, categoryId, location) }
}

fun testPost(id: String, vararg photoIds: String, caption: String? = null) = Post(
    id = id, poiId = "poi", poiTitle = null, authorId = "u1", authorName = "Ana", authorAvatarUrl = null,
    caption = caption, createdAt = null, photos = photoIds.map { Photo(it, "https://example.com/$it.jpg", 100, 100) },
)

class FakePostRepository(var result: AppResult<List<Post>> = AppResult.Success(emptyList())) : PostRepository {
    val calls = mutableListOf<Pair<String, Boolean>>()
    override suspend fun postsForPoi(poiId: String, forceRefresh: Boolean) = result.also { calls += poiId to forceRefresh }

    var byUserResult: AppResult<List<Post>> = AppResult.Success(emptyList())
    val byUserCalls = mutableListOf<String>()
    override suspend fun postsByUser(userId: String) = byUserResult.also { byUserCalls += userId }

    var createResult: AppResult<String> = AppResult.Success("new-post")
    data class Create(val poiId: String, val caption: String?, val photoCount: Int)
    val createCalls = mutableListOf<Create>()
    override suspend fun createPost(
        poiId: String,
        caption: String?,
        photos: List<edu.just.snapmap.core.image.CompressedImage>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): AppResult<String> {
        createCalls += Create(poiId, caption, photos.size)
        photos.indices.forEach { onProgress(it + 1, photos.size) }
        return createResult
    }
}

class FakeProfileRepository(
    var profileResult: AppResult<edu.just.snapmap.domain.model.Profile> = AppResult.Success(testProfile(onboarded = true)),
) : edu.just.snapmap.data.repository.ProfileRepository {
    var updateResult: AppResult<edu.just.snapmap.domain.model.Profile>? = null
    data class Update(val userId: String, val name: String, val bio: String?, val avatar: ByteArray?)
    val updates = mutableListOf<Update>()
    override suspend fun profile(userId: String) = profileResult
    override suspend fun updateProfile(userId: String, displayName: String, bio: String?, avatarJpeg: ByteArray?) =
        (updateResult ?: profileResult).also { updates += Update(userId, displayName, bio, avatarJpeg) }
}

class FakeCategoryRepository(
    var result: AppResult<List<Category>> = AppResult.Success(listOf(Category(1, "Nature"), Category(2, "Urban"))),
) : CategoryRepository {
    override suspend fun categories(forceRefresh: Boolean) = result
}

class FakeLocationProvider(var permission: Boolean = false, var location: GeoPoint? = null) : LocationProvider {
    override fun hasPermission() = permission
    override suspend fun currentLocation() = if (permission) location else null
}

val networkFailure: AppResult<Nothing> = AppResult.Failure(AppError.Network)

class FakeAuthRepository(
    initial: edu.just.snapmap.data.repository.AuthState = edu.just.snapmap.data.repository.AuthState.SignedOut,
) : edu.just.snapmap.data.repository.AuthRepository {
    override val authState = kotlinx.coroutines.flow.MutableStateFlow(initial)

    var signInResult: AppResult<Unit> = AppResult.Success(Unit)
    var signUpResult: AppResult<Unit> = AppResult.Success(Unit)
    var profileResult: AppResult<edu.just.snapmap.domain.model.Profile> = AppResult.Success(testProfile(onboarded = true))
    var onboardingResult: AppResult<Unit> = AppResult.Success(Unit)

    val signInCalls = mutableListOf<Pair<String, String>>()
    val signUpCalls = mutableListOf<Triple<String, String, String>>()
    val onboardingCalls = mutableListOf<String>()

    override suspend fun signIn(email: String, password: String) = signInResult.also {
        signInCalls += email to password
        if (it is AppResult.Success) authState.value = edu.just.snapmap.data.repository.AuthState.SignedIn("u1", email)
    }
    override suspend fun signUp(email: String, password: String, displayName: String) = signUpResult.also {
        signUpCalls += Triple(email, password, displayName)
        if (it is AppResult.Success) authState.value = edu.just.snapmap.data.repository.AuthState.SignedIn("u1", email)
    }
    override suspend fun signOut(): AppResult<Unit> {
        authState.value = edu.just.snapmap.data.repository.AuthState.SignedOut
        return AppResult.Success(Unit)
    }
    override suspend fun myProfile() = profileResult
    override suspend fun completeOnboarding(displayName: String) = onboardingResult.also { onboardingCalls += displayName }
}

fun testProfile(name: String = "Ana", onboarded: Boolean) =
    edu.just.snapmap.domain.model.Profile(id = "u1", displayName = name, bio = null, avatarUrl = null, onboarded = onboarded)
