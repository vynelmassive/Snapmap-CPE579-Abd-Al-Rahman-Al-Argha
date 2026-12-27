package edu.just.snapmap.ui.createpoi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.PrimaryButton
import edu.just.snapmap.core.designsystem.component.SnapmapTextField
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.domain.model.Category
import edu.just.snapmap.domain.model.GeoPoint
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePoiScreen(
    location: GeoPoint,
    onClose: () -> Unit,
    onCreated: (poiId: String) -> Unit,
    viewModel: CreatePoiViewModel = viewModel(factory = CreatePoiViewModel.factory(location)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.createdPoiId) { state.createdPoiId?.let(onCreated) }
    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(error.messageRes()))
        viewModel.onErrorShown()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.create_poi_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose, enabled = !state.isSaving) {
                        Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Spacing.formMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                LocationCard(state.location)
                SnapmapTextField(
                    value = state.title,
                    onValueChange = viewModel::onTitleChange,
                    label = stringResource(R.string.create_poi_field_title),
                    error = state.titleError?.let {
                        stringResource(it, CreatePoiViewModel.MIN_TITLE, CreatePoiViewModel.MAX_TITLE)
                    },
                    maxLength = CreatePoiViewModel.MAX_TITLE,
                    enabled = !state.isSaving,
                )
                CategoryPicker(
                    categories = state.categories,
                    selectedId = state.categoryId,
                    error = state.categoryError?.let { stringResource(it) },
                    loadFailed = state.categoriesError != null,
                    onRetry = viewModel::loadCategories,
                    onSelected = viewModel::onCategorySelected,
                    enabled = !state.isSaving,
                )
                SnapmapTextField(
                    value = state.description,
                    onValueChange = viewModel::onDescriptionChange,
                    label = stringResource(R.string.create_poi_field_description),
                    singleLine = false,
                    minLines = 3,
                    maxLength = CreatePoiViewModel.MAX_DESCRIPTION,
                    imeAction = ImeAction.Default,
                    enabled = !state.isSaving,
                )
                PrimaryButton(
                    text = stringResource(R.string.create_poi_action),
                    onClick = viewModel::save,
                    loading = state.isSaving,
                )
            }
        }
    }
}

@Composable
private fun LocationCard(location: GeoPoint) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null)
            Column {
                Text(stringResource(R.string.create_poi_location), style = MaterialTheme.typography.titleSmall)
                Text(
                    String.format(Locale.US, "%.5f, %.5f", location.lat, location.lng),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(
    categories: List<Category>,
    selectedId: Int?,
    error: String?,
    loadFailed: Boolean,
    onRetry: () -> Unit,
    onSelected: (Int) -> Unit,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
            OutlinedTextField(
                value = categories.firstOrNull { it.id == selectedId }?.name.orEmpty(),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.create_poi_field_category)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                enabled = enabled,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.name) },
                        onClick = {
                            onSelected(category.id)
                            expanded = false
                        },
                    )
                }
            }
        }
        if (loadFailed) {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.create_poi_categories_failed)) }
        }
    }
}
