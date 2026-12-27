package edu.just.snapmap.ui.photo

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.formatDate
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.domain.model.GalleryPhoto

@Composable
fun PhotoViewerScreen(
    poiId: String,
    startIndex: Int,
    onClose: () -> Unit,
    onReportPost: (postId: String) -> Unit = {},
    viewModel: PhotoViewerViewModel = viewModel(factory = PhotoViewerViewModel.factory(poiId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LightSystemBarIcons()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            state.isLoading -> CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            state.error != null || state.gallery.isEmpty() -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center).padding(Spacing.xl),
            ) {
                Text(
                    stringResource(state.error?.messageRes() ?: R.string.poi_no_photos),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                if (state.error != null) TextButton(onClick = viewModel::load) { Text(stringResource(R.string.action_retry)) }
            }
            else -> Gallery(state.gallery, startIndex, onReportPost)
        }
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(Spacing.xs)) {
            Icon(Icons.Filled.Close, stringResource(R.string.action_close), tint = Color.White)
        }
    }
}

@Composable
private fun Gallery(gallery: List<GalleryPhoto>, startIndex: Int, onReportPost: (String) -> Unit) {
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, gallery.lastIndex)) { gallery.size }
    var showDetails by rememberSaveable { mutableStateOf(true) }

    HorizontalPager(
        state = pagerState,
        key = { gallery[it].photo.id },
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val item = gallery[page]
        ZoomableImage(
            url = item.photo.url,
            contentDescription = item.post.caption ?: stringResource(R.string.cd_photo, page + 1, gallery.size),
            isCurrentPage = pagerState.settledPage == page,
            onTap = { showDetails = !showDetails },
        )
    }

    val current = gallery[pagerState.currentPage]
    AnimatedVisibility(visible = showDetails, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize()) {
            Text(
                stringResource(R.string.viewer_counter, pagerState.currentPage + 1, gallery.size),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = Spacing.md),
            )
            Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(Spacing.xs)) {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.cd_more_options), tint = Color.White)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.report_post)) },
                        onClick = {
                            menuOpen = false
                            onReportPost(current.post.id)
                        },
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        current.post.authorName ?: stringResource(R.string.author_unknown),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    current.post.createdAt?.let {
                        Text(formatDate(it), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                current.post.caption?.let { Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun LightSystemBarIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNav = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNav
        }
    }
}
