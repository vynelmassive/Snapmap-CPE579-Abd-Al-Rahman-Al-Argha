package edu.just.snapmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.CategoryLabel
import edu.just.snapmap.core.designsystem.component.EmptyState
import edu.just.snapmap.core.designsystem.component.PrimaryButton
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.formatDistance
import edu.just.snapmap.domain.model.Poi

@Composable
fun PoiListSheet(
    state: MapUiState,
    onModeSelected: (ListMode) -> Unit,
    onPoiClick: (Poi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    Column(modifier.fillMaxWidth()) {
        val title = when {
            state.isSearchActive -> stringResource(R.string.list_results_for, state.query.trim())
            state.listMode == ListMode.Nearby && state.userLocation != null -> stringResource(R.string.list_near_you)
            else -> stringResource(R.string.list_in_area)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!state.isListLoading) {
                Text(
                    pluralStringResource(R.plurals.place_count, state.listItems.size, state.listItems.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!state.isSearchActive) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            ) {
                val nearbyAvailable = state.userLocation != null
                SegmentedButton(
                    selected = state.listMode == ListMode.Nearby && nearbyAvailable,
                    onClick = { onModeSelected(ListMode.Nearby) },
                    enabled = nearbyAvailable,
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text(stringResource(R.string.mode_near_you)) }
                SegmentedButton(
                    selected = state.listMode == ListMode.Area || !nearbyAvailable,
                    onClick = { onModeSelected(ListMode.Area) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text(stringResource(R.string.mode_this_area)) }
            }
        }

        Box(Modifier.fillMaxWidth().height(4.dp)) {
            if (state.isListLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        if (state.listItems.isEmpty() && !state.isListLoading) {
            ListEmptyState(state)
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxListHeight)) {
                items(state.listItems, key = { it.id }) { poi ->
                    PoiRow(poi = poi, onClick = { onPoiClick(poi) })
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun ListEmptyState(state: MapUiState) {
    when {
        state.isSearchActive -> EmptyState(
            title = stringResource(R.string.empty_search_title, state.query.trim()),
            body = stringResource(R.string.empty_search_body),
        )
        state.listMode == ListMode.Nearby && state.userLocation != null -> EmptyState(
            title = stringResource(R.string.empty_nearby_title),
            body = stringResource(R.string.empty_add_hint),
        )
        state.hasLoadedArea -> EmptyState(
            title = stringResource(R.string.empty_area_title),
            body = stringResource(R.string.empty_area_body),
        )
        else -> Spacer(Modifier.height(Spacing.xxl))
    }
}

@Composable
fun PoiRow(poi: Poi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(poiSubtitle(poi), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { PoiThumbnail(poi.coverUrl, Modifier.size(56.dp)) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier,
    ) {
        Text(poi.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun poiSubtitle(poi: Poi): String = buildList {
    add(poi.categoryName)
    poi.distanceMeters?.let { add(formatDistance(it)) }
    if (poi.photoCount > 0) add(pluralStringResource(R.plurals.photo_count, poi.photoCount, poi.photoCount))
}.joinToString(" · ")

@Composable
fun PoiThumbnail(url: String?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PoiSummary(poi: Poi, onClose: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            PoiThumbnail(poi.coverUrl, Modifier.size(80.dp).clickable(onClick = onOpen))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(poi.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    CategoryLabel(poi.categoryName)
                    poi.distanceMeters?.let {
                        Text(formatDistance(it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    if (poi.photoCount == 0) stringResource(R.string.poi_no_photos)
                    else pluralStringResource(R.plurals.photo_count, poi.photoCount, poi.photoCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.action_close)) }
        }
        poi.description?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        PrimaryButton(text = stringResource(R.string.action_view_place), onClick = onOpen, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Spacing.sm))
    }
}
