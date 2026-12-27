package edu.just.snapmap.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.image.CompressedImage
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.remote.SupabaseConfig
import edu.just.snapmap.data.repository.AuthState
import edu.just.snapmap.data.repository.ReportTarget
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.testing.DemoAccount
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MemberFlowIntegrationTest {
    private val container =
        (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SnapmapApp).container
    private val client get() = container.gateway.client!!
    private lateinit var userId: String

    private val createdPois = mutableListOf<String>()
    private val createdPosts = mutableListOf<String>()

    @Before
    fun signIn() = runBlocking {
        assumeTrue("Supabase keys not configured", container.gateway.isConfigured)
        val (email, password) = DemoAccount.require()
        val result = container.authRepository.signIn(email, password)
        assertTrue("sign in: $result", result is AppResult.Success)
        userId = withTimeout(10_000) {
            container.authRepository.authState.filterIsInstance<AuthState.SignedIn>().first().userId
        }
    }

    @After
    fun cleanUp() = runBlocking {
        if (!::userId.isInitialized) return@runBlocking
        for (postId in createdPosts) {
            val paths = client.postgrest.from("photos").select { filter { eq("post_id", postId) } }
                .decodeList<kotlinx.serialization.json.JsonObject>()
                .map { it["storage_path"].toString().trim('"') }
            client.postgrest.from("posts").delete { filter { eq("id", postId) } }
            if (paths.isNotEmpty()) client.storage.from(SupabaseConfig.PHOTOS_BUCKET).delete(paths)
        }
        for (poiId in createdPois) client.postgrest.from("pois").delete { filter { eq("id", poiId) } }
        container.authRepository.signOut()
        Unit
    }

    @Test
    fun addPlacePostPhotosAndReport() = runBlocking {
        val point = GeoPoint(37.40123, -122.11456)
        val poiResult = container.poiRepository.createPoi("Instrumented test place", "Created by MemberFlowIntegrationTest", 1, point)
        assertTrue("createPoi: $poiResult", poiResult is AppResult.Success)
        val poiId = (poiResult as AppResult.Success).data.also { createdPois += it }

        val poi = container.poiRepository.poiById(poiId)
        assertTrue("poiById: $poi", poi is AppResult.Success)
        assertEquals(point.lat, (poi as AppResult.Success).data.location.lat, 1e-6)
        assertEquals("Instrumented test place", poi.data.title)

        val progress = mutableListOf<Int>()
        val postResult = container.postRepository.createPost(poiId, "Test caption", listOf(jpeg(Color.RED), jpeg(Color.BLUE))) { done, _ ->
            progress += done
        }
        assertTrue("createPost: $postResult", postResult is AppResult.Success)
        createdPosts += (postResult as AppResult.Success).data
        assertEquals(listOf(0, 1, 2), progress)

        val posts = (container.postRepository.postsForPoi(poiId, forceRefresh = true) as AppResult.Success).data
        assertEquals(1, posts.size)
        assertEquals("Test caption", posts[0].caption)
        assertEquals(2, posts[0].photos.size)
        assertTrue("photos are in the user's folder", posts[0].photos.all { it.url.contains("/photos/$userId/") })

        val mine = (container.postRepository.postsByUser(userId) as AppResult.Success).data
        assertTrue("post listed on the profile", mine.any { it.id == postResult.data && it.poiTitle == "Instrumented test place" })

        val report = container.reportRepository.report(ReportTarget.Place(poiId), "Instrumented test report")
        assertTrue("report: $report", report is AppResult.Success)
    }

    @Test
    fun failedPostLeavesNoFilesBehind() = runBlocking {
        val before = filesInMyFolder()
        val result = container.postRepository.createPost(UUID.randomUUID().toString(), null, listOf(jpeg(Color.GREEN), jpeg(Color.YELLOW)))
        assertTrue("expected failure, got $result", result is AppResult.Failure)
        assertEquals("uploaded files were removed", before, filesInMyFolder())
    }

    private suspend fun filesInMyFolder(): Set<String> =
        client.storage.from(SupabaseConfig.PHOTOS_BUCKET).list(userId).map { it.name }.toSet()

    private fun jpeg(color: Int): CompressedImage {
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(color)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return CompressedImage(out.toByteArray(), bitmap.width, bitmap.height)
    }
}
