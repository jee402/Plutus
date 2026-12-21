package com.pennywiseai.tracker.presentation.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.ui.components.CategoryAvatar
import com.pennywiseai.tracker.ui.components.CategoryEditDialog
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.cards.PennyWiseCardV2
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.readableOn
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onNavigateBack: () -> Unit,
    onManageTags: () -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel()
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val showAddEditDialog by viewModel.showAddEditDialog.collectAsStateWithLifecycle()
    val editingCategory by viewModel.editingCategory.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmTemplate by remember { mutableStateOf(false) }
    var confirmCleanup by remember { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var mergeSource by remember { mutableStateOf<CategoryEntity?>(null) }
    var mergeTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    if (confirmCleanup) {
        AlertDialog(
            onDismissRequest = { confirmCleanup = false },
            title = { Text(stringResource(R.string.plutus_archive_legacy)) },
            text = { Text(stringResource(R.string.plutus_archive_legacy_message)) },
            confirmButton = {
                TextButton(onClick = { confirmCleanup = false; viewModel.archiveLegacyCategories() }) {
                    Text(stringResource(R.string.plutus_archive_legacy))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCleanup = false }) { Text(stringResource(R.string.accounts_action_cancel)) }
            }
        )
    }
    val source = mergeSource
    val target = mergeTarget
    if (source != null && target == null) {
        QuickCategoryPickerSheet(
            currentCategory = source.name,
            categories = categories.filter { !it.isHidden && it.id != source.id && it.isIncome == source.isIncome },
            onCategorySelected = { name -> mergeTarget = categories.firstOrNull { it.name == name } },
            onDismiss = { mergeSource = null }
        )
    }
    if (source != null && target != null) {
        AlertDialog(
            onDismissRequest = { mergeSource = null; mergeTarget = null },
            title = { Text(stringResource(R.string.plutus_merge_category)) },
            text = { Text(stringResource(R.string.plutus_merge_message, source.name, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.mergeCategories(source.id, target.id)
                    mergeSource = null
                    mergeTarget = null
                }) { Text(stringResource(R.string.plutus_merge_category)) }
            },
            dismissButton = {
                TextButton(onClick = { mergeSource = null; mergeTarget = null }) {
                    Text(stringResource(R.string.accounts_action_cancel))
                }
            }
        )
    }
    if (confirmTemplate) {
        AlertDialog(
            onDismissRequest = { confirmTemplate = false },
            title = { Text(stringResource(R.string.plutus_template_title)) },
            text = { Text(stringResource(R.string.plutus_template_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmTemplate = false; viewModel.loadPersonalCategories() }) {
                    Text(stringResource(R.string.plutus_template_title))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmTemplate = false }) { Text(stringResource(R.string.accounts_action_cancel)) }
            }
        )
    }

    // Show snackbar messages
    val snackbarText = snackbarMessage?.asString()
    LaunchedEffect(snackbarMessage) {
        snackbarText?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearSnackbarMessage()
            }
        }
    }

    // Group categories by type
    val listedCategories = categories.filter { it.isHidden == showArchived }
    val expenseCategories = listedCategories.filter { !it.isIncome }
    val incomeCategories = listedCategories.filter { it.isIncome }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                revealAmountsAction = false, // shows no amounts
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.categories_title),
                hasBackButton = true,
                navigationContent = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.categories_back))
                    }
                },
                hazeState = hazeState
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(data, shape = MaterialTheme.shapes.large)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.showAddDialog() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.categories_add))
            }
        }
    ) { paddingValues ->
        val lazyListState = rememberLazyListState()
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = 100.dp // Space for FAB
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            item {
                OutlinedButton(
                    onClick = onManageTags,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Label, contentDescription = null)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(R.string.plutus_tags_title))
                }
                OutlinedButton(onClick = { confirmTemplate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.plutus_template_title))
                }
                OutlinedButton(onClick = { confirmCleanup = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.plutus_archive_legacy))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(selected = !showArchived, onClick = { showArchived = false },
                        label = { Text(stringResource(R.string.plutus_active_categories)) })
                    FilterChip(selected = showArchived, onClick = { showArchived = true },
                        label = { Text(stringResource(R.string.plutus_archived_categories, categories.count { it.isHidden })) })
                }
                Text(
                    text = stringResource(R.string.plutus_categories_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm)
                )
            }
            // Expense Categories Section
            if (expenseCategories.isNotEmpty()) {
                item {
                    SectionHeaderV2(title = stringResource(R.string.categories_expense_section))
                }

                items(
                    items = expenseCategories,
                    key = { it.id }
                ) { category ->
                    // Sub-categories sit indented under their parent (#374).
                    Box(modifier = Modifier.animateItem().padding(start = if (category.parentId != null) Spacing.lg else Spacing.none)) {
                        CategoryItem(
                            category = category,
                            onClick = { viewModel.showEditDialog(category) },
                            onToggleHidden = { viewModel.toggleCategoryHidden(category.id) }
                        )
                    }
                }
            }

            // Income Categories Section
            if (incomeCategories.isNotEmpty()) {
                item {
                    SectionHeaderV2(title = stringResource(R.string.categories_income_section))
                }

                items(
                    items = incomeCategories,
                    key = { it.id }
                ) { category ->
                    Box(modifier = Modifier.animateItem().padding(start = if (category.parentId != null) Spacing.lg else Spacing.none)) {
                        CategoryItem(
                            category = category,
                            onClick = { viewModel.showEditDialog(category) },
                            onToggleHidden = { viewModel.toggleCategoryHidden(category.id) }
                        )
                    }
                }
            }
        }
    }

    // Add/Edit Dialog
    if (showAddEditDialog) {
        CategoryEditDialog(
            category = editingCategory,
            // A built-in keeps its type and stays top-level; only name/colour/icon change.
            lockType = editingCategory?.isSystem == true,
            parentOptions = if (editingCategory?.isSystem == true) emptyList() else categories,
            onDismiss = { viewModel.hideDialog() },
            onSave = { name, color, isIncome, icon, parentId ->
                viewModel.saveCategory(name, color, isIncome, icon, parentId)
            },
            onSaveWithReimbursement = { name, color, isIncome, icon, parentId, reimbursementDefault ->
                viewModel.saveCategory(name, color, isIncome, icon, parentId, reimbursementDefault)
            },
            onArchive = editingCategory?.takeUnless { it.isHidden }?.let { cat ->
                { viewModel.archiveCategory(cat.id); viewModel.hideDialog() }
            },
            onMerge = editingCategory?.takeIf { cat ->
                !cat.isSystem && categories.none { it.parentId == cat.id } &&
                    categories.any { it.id != cat.id && !it.isHidden && it.isIncome == cat.isIncome }
            }?.let { cat ->
                { viewModel.hideDialog(); mergeSource = cat }
            },
            saveError = saveError?.asString()
        )
    }
}

@Composable
private fun CategoryItem(
    category: CategoryEntity,
    onClick: (() -> Unit)?,
    onToggleHidden: () -> Unit = {}
) {
    PennyWiseCardV2(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimensions.Padding.content),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Category icon and name. A hidden one's name is dimmed so it reads as tucked
            // away, but only as far as it still reads; the controls stay at full strength.
            val ink = LocalContentColor.current
            val card = MaterialTheme.colorScheme.surfaceContainerLow
            val hiddenInk = remember(ink, card) { hiddenCategoryInk(ink, card) }
            CategoryAvatar(category = category)
            CompositionLocalProvider(LocalContentColor provides if (category.isHidden) hiddenInk else ink) {
                Text(
                    text = categoryLabel(category.name),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = Spacing.md)
                )
            }

            // Hide / unhide toggle — available for every category, including
            // system defaults (the whole point of #736).
            IconButton(onClick = onToggleHidden, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    imageVector = if (category.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(
                        if (category.isHidden) R.string.categories_show_category else R.string.categories_hide_category
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            }

            // System badge
            if (category.isSystem) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(start = Spacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.categories_system_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(
                            horizontal = Spacing.sm,
                            vertical = Spacing.xs
                        )
                    )
                }
            } else {
                // Edit icon for non-system categories
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(R.string.categories_action_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(Dimensions.Icon.medium)
                        .padding(start = Spacing.sm)
                )
            }
        }
    }
}

/**
 * A hidden category's name: [ink] faded toward the [card], but never under 4.5:1 there.
 * A flat 55% fade fell to 2.5:1 in Rosé Pine light; this keeps the dimming wherever the
 * ink has contrast to spare and stops at the text floor.
 */
internal fun hiddenCategoryInk(ink: Color, card: Color): Color =
    ink.copy(alpha = Dimensions.Alpha.medium).compositeOver(card).readableOn(listOf(card))
