package edu.just.snapmap.ui.navigation

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.data.repository.ReportTarget
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.ui.createpoi.CreatePoiScreen
import edu.just.snapmap.ui.report.ReportDialog
import edu.just.snapmap.ui.upload.UploadPostScreen
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import edu.just.snapmap.R
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.data.repository.AuthState
import edu.just.snapmap.ui.auth.AuthOutcome
import edu.just.snapmap.ui.auth.LoginScreen
import edu.just.snapmap.ui.auth.OnboardingScreen
import edu.just.snapmap.ui.auth.RegisterScreen
import edu.just.snapmap.ui.map.MapRoute
import edu.just.snapmap.ui.photo.PhotoViewerScreen
import edu.just.snapmap.ui.poi.PoiDetailsScreen
import edu.just.snapmap.ui.profile.EditProfileScreen
import edu.just.snapmap.ui.profile.ProfileScreen

@Composable
fun SnapmapNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val authRepository = (LocalContext.current.applicationContext as SnapmapApp).container.authRepository
    val authState by authRepository.authState.collectAsStateWithLifecycle()

    val back: () -> Unit = { if (navController.previousBackStackEntry != null) navController.popBackStack() }

    var loginPrompt by rememberSaveable { mutableStateOf<Int?>(null) }
    fun requireMember(@StringRes reason: Int, action: () -> Unit) {
        if (authState is AuthState.SignedIn) action() else loginPrompt = reason
    }

    val container = (LocalContext.current.applicationContext as SnapmapApp).container
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var reportSending by remember { mutableStateOf(false) }
    fun report(target: ReportTarget) = requireMember(R.string.gate_report) { reportTarget = target }

    NavHost(navController = navController, startDestination = MapRoute, modifier = modifier) {
        composable<MapRoute> {
            MapRoute(
                onOpenProfile = {
                    if (authState is AuthState.SignedIn) navController.navigate(ProfileRoute)
                    else navController.navigate(LoginRoute(openProfile = true))
                },
                onCreatePoiAt = { point ->
                    requireMember(R.string.gate_add_place) { navController.navigate(CreatePoiRoute(point.lat, point.lng)) }
                },
                onOpenPoi = { id -> navController.navigate(PoiDetailsRoute(id)) },
            )
        }
        composable<PoiDetailsRoute> { entry ->
            val route = entry.toRoute<PoiDetailsRoute>()
            PoiDetailsScreen(
                poiId = route.poiId,
                onBack = back,
                onOpenPhoto = { index -> navController.navigate(PhotoViewerRoute(route.poiId, index)) },
                onAddPhotos = { requireMember(R.string.gate_add_photos) { navController.navigate(UploadPostRoute(route.poiId)) } },
                onReport = { report(ReportTarget.Place(route.poiId)) },
            )
        }
        composable<PhotoViewerRoute> { entry ->
            val route = entry.toRoute<PhotoViewerRoute>()
            PhotoViewerScreen(
                poiId = route.poiId,
                startIndex = route.startIndex,
                onClose = back,
                onReportPost = { postId -> report(ReportTarget.PostTarget(postId)) },
            )
        }

        composable<LoginRoute> { entry ->
            val route = entry.toRoute<LoginRoute>()
            LoginScreen(
                onBack = back,
                onCreateAccount = {
                    navController.navigate(RegisterRoute(route.openProfile)) { popUpTo<LoginRoute> { inclusive = true } }
                },
                onSignedIn = { outcome -> navController.afterSignIn(outcome, route.openProfile) },
            )
        }
        composable<RegisterRoute> { entry ->
            val route = entry.toRoute<RegisterRoute>()
            RegisterScreen(
                onBack = back,
                onHaveAccount = {
                    navController.navigate(LoginRoute(route.openProfile)) { popUpTo<RegisterRoute> { inclusive = true } }
                },
                onRegistered = { outcome -> navController.afterSignIn(outcome, route.openProfile) },
            )
        }
        composable<OnboardingRoute> { entry ->
            val route = entry.toRoute<OnboardingRoute>()
            OnboardingScreen(onDone = {
                navController.popBackStack()
                if (route.openProfile) navController.navigate(ProfileRoute)
            })
        }

        composable<ProfileRoute> {
            LaunchedEffect(authState) { if (authState is AuthState.SignedOut) back() }
            ProfileScreen(
                onBack = back,
                onEditProfile = { navController.navigate(EditProfileRoute) },
                onUploadPost = { navController.navigate(UploadPostRoute()) },
                onOpenPoi = { id -> navController.navigate(PoiDetailsRoute(id)) },
            )
        }
        composable<EditProfileRoute> { EditProfileScreen(onClose = back) }
        composable<CreatePoiRoute> { entry ->
            val route = entry.toRoute<CreatePoiRoute>()
            CreatePoiScreen(
                location = GeoPoint(route.lat, route.lng),
                onClose = back,
                onCreated = { poiId ->
                    navController.navigate(PoiDetailsRoute(poiId)) { popUpTo<CreatePoiRoute> { inclusive = true } }
                },
            )
        }
        composable<UploadPostRoute> { entry ->
            val route = entry.toRoute<UploadPostRoute>()
            UploadPostScreen(
                poiId = route.poiId,
                onClose = back,
                onPosted = {
                    Toast.makeText(context, R.string.upload_done, Toast.LENGTH_SHORT).show()
                    back()
                },
            )
        }
    }

    reportTarget?.let { target ->
        ReportDialog(
            title = if (target is ReportTarget.Place) R.string.report_place else R.string.report_post,
            isSending = reportSending,
            onDismiss = { reportTarget = null },
            onSubmit = { reason ->
                reportSending = true
                scope.launch {
                    val result = container.reportRepository.report(target, reason)
                    reportSending = false
                    val message = when (result) {
                        is AppResult.Success -> {
                            reportTarget = null
                            context.getString(R.string.report_sent)
                        }
                        is AppResult.Failure -> context.getString(result.error.messageRes())
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    loginPrompt?.let { reason ->
        AlertDialog(
            onDismissRequest = { loginPrompt = null },
            title = { Text(stringResource(R.string.gate_title)) },
            text = { Text(stringResource(reason)) },
            confirmButton = {
                TextButton(onClick = {
                    loginPrompt = null
                    navController.navigate(LoginRoute())
                }) { Text(stringResource(R.string.login_action)) }
            },
            dismissButton = {
                TextButton(onClick = { loginPrompt = null }) { Text(stringResource(R.string.action_not_now)) }
            },
        )
    }
}

private fun NavHostController.afterSignIn(outcome: AuthOutcome, openProfile: Boolean) {
    popBackStack()
    when (outcome) {
        AuthOutcome.NeedsOnboarding -> navigate(OnboardingRoute(openProfile))
        AuthOutcome.Finished -> if (openProfile) navigate(ProfileRoute)
    }
}
