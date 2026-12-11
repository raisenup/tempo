package com.raisen.tempo.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.feature.tempo.CategoryEditorDialogState
import com.raisen.tempo.feature.tempo.CategoryOptionUiModel
import com.raisen.tempo.feature.tempo.SettingsUiModel
import com.raisen.tempo.ui.theme.DarkTempoColors
import com.raisen.tempo.ui.theme.LightTempoColors
import com.raisen.tempo.ui.theme.MidnightTempoColors
import com.raisen.tempo.ui.theme.TempoBg
import com.raisen.tempo.ui.theme.TempoFocusAccent
import com.raisen.tempo.ui.theme.TempoFocusContainer
import com.raisen.tempo.ui.theme.TempoLagAccent
import com.raisen.tempo.ui.theme.TempoOnSurface
import com.raisen.tempo.ui.theme.TempoOnSurfaceMuted
import com.raisen.tempo.ui.theme.TempoOutline
import com.raisen.tempo.ui.theme.TempoSurface
import com.raisen.tempo.ui.theme.TempoSurfaceVariant

@Composable
fun SettingsScreen(
    settings: SettingsUiModel,
    onNavigateBack: () -> Unit,
    onToggleAutoStart: (Boolean) -> Unit,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onVinylColorSelected: (Long?) -> Unit,
    onOpenAddCategory: () -> Unit,
    onOpenEditCategory: (String) -> Unit,
    onCategoryEditorNameChanged: (String) -> Unit,
    onCategoryEditorColorSelected: (Long) -> Unit,
    onDismissCategoryEditor: () -> Unit,
    onSaveCategoryEditor: () -> Unit,
    onDeleteCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    settings.editorDialog?.let { dialog ->
        CategoryEditorDialog(
            dialog = dialog,
            paletteColorsArgb = settings.colorPaletteArgb,
            onNameChanged = onCategoryEditorNameChanged,
            onColorSelected = onCategoryEditorColorSelected,
            onSave = onSaveCategoryEditor,
            onDismiss = onDismissCategoryEditor
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "settings-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TempoOnSurface
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TempoOnSurface
                )
            }
        }

        item(key = "appearance-section") {
            AppearanceSectionCard(
                themeMode = settings.themeMode,
                highContrast = settings.highContrast,
                selectedVinylColorArgb = settings.selectedVinylColorArgb,
                vinylColorPaletteArgb = settings.vinylColorPaletteArgb,
                onThemeModeSelected = onThemeModeSelected,
                onToggleHighContrast = onToggleHighContrast,
                onVinylColorSelected = onVinylColorSelected
            )
        }

        item(key = "queue-playback-section") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = TempoSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, TempoOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "PLAYBACK",
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoOnSurfaceMuted
                    )

                    SettingsToggleRow(
                        title = "Auto-start next track",
                        subtitle = "Automatically begin the next queued task after Next Track",
                        checked = settings.autoStartNextTrack,
                        onCheckedChange = onToggleAutoStart
                    )
                }
            }
        }

        item(key = "categories-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Category Presets",
                        style = MaterialTheme.typography.titleMedium,
                        color = TempoOnSurface
                    )
                    Text(
                        text = "Used across quick add, queue, player, and review",
                        style = MaterialTheme.typography.bodySmall,
                        color = TempoOnSurfaceMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenAddCategory,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        items(
            items = settings.categories,
            key = { it.id }
        ) { category ->
            CategoryPresetRow(
                category = category,
                onEdit = { onOpenEditCategory(category.id) },
                onDelete = { onDeleteCategory(category.id) }
            )
        }

        if (settings.categories.size <= 1) {
            item(key = "last-category-hint") {
                Text(
                    text = "At least one category preset must remain for quick task creation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TempoOnSurfaceMuted
                )
            }
        }
    }
}

@Composable
private fun AppearanceSectionCard(
    themeMode: AppThemeMode,
    highContrast: Boolean,
    selectedVinylColorArgb: Long?,
    vinylColorPaletteArgb: List<Long>,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onVinylColorSelected: (Long?) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "APPEARANCE",
                style = MaterialTheme.typography.labelSmall,
                color = TempoOnSurfaceMuted
            )

            // Theme selector: Dark / Midnight / Light
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TempoOnSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOptionPill(
                        label = "Dark",
                        previewBg = DarkTempoColors.bg,
                        previewAccent = DarkTempoColors.focusAccent,
                        selected = themeMode == AppThemeMode.DARK,
                        onClick = { onThemeModeSelected(AppThemeMode.DARK) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOptionPill(
                        label = "Midnight",
                        previewBg = MidnightTempoColors.bg,
                        previewAccent = MidnightTempoColors.focusAccent,
                        selected = themeMode == AppThemeMode.MIDNIGHT,
                        onClick = { onThemeModeSelected(AppThemeMode.MIDNIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOptionPill(
                        label = "Light",
                        previewBg = LightTempoColors.bg,
                        previewAccent = LightTempoColors.focusAccent,
                        selected = themeMode == AppThemeMode.LIGHT,
                        onClick = { onThemeModeSelected(AppThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SettingsToggleRow(
                title = "High contrast",
                subtitle = "Boosts contrast of surfaces, borders, and text",
                checked = highContrast,
                onCheckedChange = onToggleHighContrast
            )

            HorizontalDivider(color = TempoOutline)

            // Vinyl disc color picker: Auto (Active Category) + curated palette
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Vinyl disc color",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TempoOnSurface
                    )
                    Text(
                        text = if (selectedVinylColorArgb == null) {
                            "Follows active track category color"
                        } else {
                            "Fixed custom accent on vinyl label & progress ring"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TempoOnSurfaceMuted
                    )
                }

                val isAutoSelected = selectedVinylColorArgb == null
                Surface(
                    onClick = { onVinylColorSelected(null) },
                    color = if (isAutoSelected) TempoFocusContainer else TempoSurfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (isAutoSelected) 1.5.dp else 1.dp,
                        color = if (isAutoSelected) TempoFocusAccent else TempoOutline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (isAutoSelected) TempoFocusAccent else TempoOnSurfaceMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Auto · Track category",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isAutoSelected) TempoFocusAccent else TempoOnSurface
                            )
                        }
                        if (isAutoSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = TempoFocusAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    vinylColorPaletteArgb.chunked(5).forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowColors.forEach { colorArgb ->
                                val isSelected = selectedVinylColorArgb == colorArgb
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorArgb))
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(2.5.dp, TempoOnSurface, CircleShape)
                                            } else {
                                                Modifier.border(1.dp, TempoOutline, CircleShape)
                                            }
                                        )
                                        .clickable { onVinylColorSelected(colorArgb) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected vinyl color",
                                            tint = Color(0xFF0B0C0E),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionPill(
    label: String,
    previewBg: Color,
    previewAccent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            TempoFocusAccent.copy(alpha = 0.16f).compositeOver(TempoSurfaceVariant)
        } else {
            TempoSurfaceVariant
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) TempoFocusAccent else TempoOutline
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(previewBg)
                    .border(1.5.dp, previewAccent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(previewAccent)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TempoFocusAccent else TempoOnSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = TempoOnSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TempoOnSurfaceMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun CategoryPresetRow(
    category: CategoryOptionUiModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        color = TempoSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(category.colorArgb))
            )

            Text(
                text = category.name,
                style = MaterialTheme.typography.titleMedium,
                color = TempoOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit category",
                    tint = TempoOnSurfaceMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                enabled = category.canDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete category",
                    tint = if (category.canDelete) TempoOnSurfaceMuted else TempoOutline,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CategoryEditorDialog(
    dialog: CategoryEditorDialogState,
    paletteColorsArgb: List<Long>,
    onNameChanged: (String) -> Unit,
    onColorSelected: (Long) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val isEditing = dialog.editingCategoryId != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TempoSurface,
        titleContentColor = TempoOnSurface,
        textContentColor = TempoOnSurfaceMuted,
        title = {
            Text(text = if (isEditing) "Edit category" else "New category")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = onNameChanged,
                    label = { Text("Category name") },
                    singleLine = true,
                    isError = dialog.nameError != null,
                    supportingText = dialog.nameError?.let { errorText ->
                        { Text(text = errorText, color = TempoLagAccent) }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (dialog.isSaveEnabled) onSave() }),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = TempoOnSurfaceMuted
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    paletteColorsArgb.chunked(5).forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowColors.forEach { colorArgb ->
                                val isSelected = colorArgb == dialog.selectedColorArgb
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorArgb))
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(2.5.dp, TempoOnSurface, CircleShape)
                                            } else {
                                                Modifier.border(1.dp, TempoSurfaceVariant, CircleShape)
                                            }
                                        )
                                        .clickable { onColorSelected(colorArgb) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected color",
                                            tint = TempoBg,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isEditing) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Renaming updates tasks in today's queue. Past archived days keep their original snapshot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TempoOnSurfaceMuted
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = dialog.isSaveEnabled
            ) {
                Text(
                    text = "Save",
                    color = if (dialog.isSaveEnabled) TempoFocusAccent else TempoOnSurfaceMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = TempoOnSurfaceMuted)
            }
        }
    )
}
