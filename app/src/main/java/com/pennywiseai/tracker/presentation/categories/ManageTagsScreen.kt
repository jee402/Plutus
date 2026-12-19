package com.pennywiseai.tracker.presentation.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageTagsScreen(
    onNavigateBack: () -> Unit,
    viewModel: ManageTagsViewModel = hiltViewModel()
) {
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.plutus_tags_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.categories_back))
                    }
                }
            )
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                stringResource(R.string.plutus_tags_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            FilledTonalButton(onClick = { viewModel.edit() }, enabled = tags != null) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(stringResource(R.string.plutus_tags_create), Modifier.padding(start = Spacing.sm))
            }
            val rows = tags
            when {
                rows == null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                rows.isEmpty() -> Text(stringResource(R.string.plutus_tags_empty))
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    items(rows, key = { it.id }) { tag ->
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(
                                Modifier.fillMaxWidth().padding(Spacing.smd),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(tag.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        pluralStringResource(R.plurals.plutus_tags_links, tag.linkCount, tag.linkCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.edit(tag) }) {
                                    Icon(Icons.Default.Edit, stringResource(R.string.plutus_tags_rename))
                                }
                                IconButton(onClick = { viewModel.delete(tag) }) {
                                    Icon(Icons.Default.Delete, stringResource(R.string.plutus_tags_delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editor?.let { state ->
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = {
                Text(stringResource(when {
                    state.deleting -> R.string.plutus_tags_delete
                    state.tag != null -> R.string.plutus_tags_rename
                    else -> R.string.plutus_tags_create
                }))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (state.deleting) {
                        Text(stringResource(R.string.plutus_tags_delete_confirm, state.name))
                    } else {
                        OutlinedTextField(
                            value = state.name,
                            onValueChange = viewModel::changeName,
                            label = { Text(stringResource(R.string.plutus_tags_name)) },
                            singleLine = true,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    state.error?.let { error ->
                        Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::commit,
                    enabled = !state.busy && (state.deleting || state.name.isNotBlank())
                ) {
                    Text(stringResource(if (state.deleting) R.string.plutus_tags_delete else R.string.plutus_tags_save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismiss, enabled = !state.busy) {
                    Text(stringResource(R.string.accounts_action_cancel))
                }
            }
        )
    }
}
