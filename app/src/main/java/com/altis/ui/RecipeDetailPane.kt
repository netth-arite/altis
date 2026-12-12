package com.altis.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.altis.domain.IngredientItem
import com.altis.domain.ParsedRecipe
import com.altis.domain.StepTimerParser
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.launch

private enum class DetailSegment { Ingredients, Directions }

private val WarmIngredientHighlight = Color(0xFF944722)
private val ScaleSteps = listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0)

@Composable
fun RecipeDetailPane(
    recipe: ParsedRecipe,
    isSaved: Boolean,
    scale: Double,
    hasActiveKey: Boolean,
    estimatingMacros: Boolean,
    statusError: String?,
    onScaleChange: (Double) -> Unit,
    onBack: () -> Unit,
    onOpenCookMode: () -> Unit,
    onEdit: () -> Unit,
    onSaveToVault: () -> Unit,
    onChangeImageUrl: (String?) -> Unit,
    onDelete: (() -> Unit)?,
    onEstimateNutrition: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSegment by remember(recipe) { mutableStateOf(DetailSegment.Ingredients) }
    var checkedIngredients by remember(recipe) { mutableStateOf(emptySet<Int>()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            photoError = null
            RecipePhotoStorage.savePickedPhoto(context, uri)
                .onSuccess { savedPath -> onChangeImageUrl(savedPath) }
                .onFailure { err -> photoError = err.message ?: "Could not load selected photo." }
        }
    }

    val totalDurationSeconds = remember(recipe.steps) {
        recipe.steps.sumOf { step ->
            StepTimerParser.extractDurations(step).sumOf { it.seconds }
        }
    }

    val shareRecipeText = remember(recipe, scale) {
        buildString {
            appendLine(recipe.title)
            appendLine()
            appendLine("Ingredients:")
            recipe.ingredients.forEach { item ->
                val qty = item.formattedQuantity(scale)
                val cleanQty = qty.takeIf { it.isNotBlank() && it != "—" && it != "-" }.orEmpty()
                appendLine(if (cleanQty.isBlank()) "- ${item.name}" else "- $cleanQty ${item.name}")
            }
            if (recipe.steps.isNotEmpty()) {
                appendLine()
                appendLine("Directions:")
                recipe.steps.forEachIndexed { idx, step ->
                    appendLine("${idx + 1}. $step")
                }
            }
        }
    }

    fun launchShareSheet() {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, recipe.title)
            putExtra(Intent.EXTRA_TEXT, shareRecipeText)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share recipe"))
    }

    val ingredientKeywords = remember(recipe.ingredients) {
        extractIngredientKeywords(recipe.ingredients)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.page
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            DetailTopControls(
                title = recipe.title,
                isSaved = isSaved,
                hasPhoto = !recipe.imageUrl.isNullOrBlank(),
                menuExpanded = menuExpanded,
                onMenuExpandedChange = { menuExpanded = it },
                onBack = onBack,
                onShare = ::launchShareSheet,
                onEdit = onEdit,
                onOpenCookMode = onOpenCookMode,
                onSaveToRecipes = onSaveToVault,
                onPickPhoto = { photoPicker.launch("image/*") },
                onRemovePhoto = { onChangeImageUrl(null) },
                onDelete = onDelete,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item {
                    if (!recipe.imageUrl.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 4.dp)
                                .height(230.dp),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, palette.hairline),
                            color = palette.raised
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                RemoteRecipeImage(
                                    imageUrl = recipe.imageUrl,
                                    title = recipe.title,
                                    subtitleBadge = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.card.copy(alpha = 0.92f),
                                    border = BorderStroke(1.dp, palette.hairline),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { photoPicker.launch("image/*") }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AltisIcon(AltisIconType.Photo, palette.inkPrimary, size = 14.dp)
                                        Text(
                                            text = "Change photo",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = palette.inkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { photoPicker.launch("image/*") },
                            shape = RoundedCornerShape(16.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AltisIcon(AltisIconType.Photo, palette.accent, size = 18.dp)
                                    Text(
                                        text = "Add cover photo",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.inkPrimary
                                    )
                                }
                                Text(
                                    text = "Gallery",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkMuted
                                )
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = recipe.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary
                        )

                        val metaParts = buildList {
                            recipe.sourceHandle?.takeIf { it.isNotBlank() }?.let { add(it) }
                            add("${recipe.ingredients.size} ingredients")
                            if (recipe.steps.isNotEmpty()) add("${recipe.steps.size} steps")
                            if (totalDurationSeconds >= 60) {
                                add("Timers: ${formatSummaryDuration(totalDurationSeconds)}")
                            }
                        }
                        Text(
                            text = metaParts.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionButton(
                            icon = AltisIconType.Cook,
                            label = "Cook",
                            highlighted = true,
                            onClick = onOpenCookMode,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionButton(
                            icon = AltisIconType.Edit,
                            label = "Edit",
                            highlighted = false,
                            onClick = onEdit,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionButton(
                            icon = if (isSaved) AltisIconType.Check else AltisIconType.Backup,
                            label = if (isSaved) "Saved" else "Save",
                            highlighted = false,
                            onClick = onSaveToVault,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                val displayError = photoError ?: statusError
                if (displayError != null) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.negative.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.negative,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                item {
                    SegmentedPillSwitcher(
                        selected = selectedSegment,
                        onSelect = { selectedSegment = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 14.dp)
                    )
                }

                if (selectedSegment == DetailSegment.Ingredients) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ScaleStepperPill(
                                        scale = scale,
                                        onScaleChange = onScaleChange
                                    )

                                    val hasChecked = checkedIngredients.isNotEmpty()
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = palette.page.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, palette.hairline),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                if (scale != 1.0) {
                                                    onScaleChange(1.0)
                                                } else if (hasChecked) {
                                                    checkedIngredients = emptySet()
                                                } else {
                                                    onOpenCookMode()
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = when {
                                                scale != 1.0 -> "Reset 1x"
                                                hasChecked -> "Clear ticks"
                                                else -> "Cook"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.inkPrimary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                        )
                                    }
                                }

                                if (recipe.ingredients.isEmpty()) {
                                    Text(
                                        text = "No ingredients parsed yet. Tap Edit to add them.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.inkMuted,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        recipe.ingredients.forEachIndexed { idx, item ->
                                            val checked = idx in checkedIngredients
                                            val rawQty = item.formattedQuantity(scale)
                                            val displayQty = rawQty
                                                .takeIf { it.isNotBlank() && it != "—" && it != "-" }
                                                .orEmpty()

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        checkedIngredients = if (checked) {
                                                            checkedIngredients - idx
                                                        } else {
                                                            checkedIngredients + idx
                                                        }
                                                    }
                                                    .padding(vertical = 13.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(
                                                    text = buildAnnotatedString {
                                                        if (displayQty.isNotBlank()) {
                                                            withStyle(
                                                                SpanStyle(
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (checked) palette.inkMuted else palette.accent
                                                                )
                                                            ) {
                                                                append(displayQty)
                                                                append(" ")
                                                            }
                                                        }
                                                        withStyle(
                                                            SpanStyle(
                                                                fontWeight = FontWeight.Normal,
                                                                color = if (checked) palette.inkMuted else palette.inkPrimary
                                                            )
                                                        ) {
                                                            append(item.name)
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(if (checked) palette.accent else Color.Transparent)
                                                        .border(
                                                            width = 1.5.dp,
                                                            color = if (checked) palette.accent else palette.hairline.copy(alpha = 0.5f),
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (checked) {
                                                        AltisIcon(
                                                            type = AltisIconType.Check,
                                                            tint = palette.onAccent,
                                                            size = 12.dp,
                                                            strokeWidth = 2.1.dp
                                                        )
                                                    }
                                                }
                                            }

                                            if (idx < recipe.ingredients.lastIndex) {
                                                HorizontalDivider(
                                                    thickness = 1.dp,
                                                    color = palette.hairline.copy(alpha = 0.55f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    item {
                        NutritionCard(
                            recipe = recipe,
                            scale = scale,
                            hasActiveKey = hasActiveKey,
                            estimatingMacros = estimatingMacros,
                            onEstimateNutrition = onEstimateNutrition,
                            onOpenSettings = onOpenSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        )
                    }
                } else {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                if (recipe.steps.isEmpty()) {
                                    Text(
                                        text = "No directions parsed yet. Tap Edit to add steps.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.inkMuted
                                    )
                                } else {
                                    recipe.steps.forEachIndexed { index, step ->
                                        val durations = remember(step) { StepTimerParser.extractDurations(step) }
                                        val formattedStep = remember(step, ingredientKeywords) {
                                            highlightStepText(
                                                step = step,
                                                ingredientKeywords = ingredientKeywords,
                                                defaultColor = palette.inkPrimary,
                                                highlightColor = WarmIngredientHighlight
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = palette.raised
                                            ) {
                                                Text(
                                                    text = "Step ${index + 1}",
                                                    style = AltisMonoFigure.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.accent,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = formattedStep,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 15.5.sp,
                                                    lineHeight = 23.sp
                                                )
                                            )

                                            if (durations.isNotEmpty()) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.padding(top = 2.dp)
                                                ) {
                                                    durations.forEach { d ->
                                                        Surface(
                                                            shape = RoundedCornerShape(14.dp),
                                                            color = palette.raised.copy(alpha = 0.7f),
                                                            border = BorderStroke(1.dp, palette.hairline),
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .clickable(onClick = onOpenCookMode)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                AltisIcon(AltisIconType.Cook, palette.accent, size = 13.dp)
                                                                Text(
                                                                    text = d.label,
                                                                    style = AltisMonoFigure,
                                                                    color = palette.inkPrimary
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (index < recipe.steps.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 1.dp,
                                                color = palette.hairline.copy(alpha = 0.55f)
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
}

@Composable
private fun DetailTopControls(
    title: String,
    isSaved: Boolean,
    hasPhoto: Boolean,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onOpenCookMode: () -> Unit,
    onSaveToRecipes: () -> Unit,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        SquareIconButton(
            icon = AltisIconType.Back,
            onClick = onBack
        )

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SquareIconButton(
                icon = AltisIconType.Share,
                onClick = onShare
            )
            Box {
                SquareIconButton(
                    icon = AltisIconType.MoreDots,
                    onClick = { onMenuExpandedChange(true) }
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { onMenuExpandedChange(false) },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = palette.card
                ) {
                    DropdownMenuItem(
                        leadingIcon = { AltisIcon(AltisIconType.Photo, palette.inkPrimary, size = 18.dp) },
                        text = { Text(if (hasPhoto) "Change Photo" else "Add Photo", color = palette.inkPrimary) },
                        onClick = {
                            onMenuExpandedChange(false)
                            onPickPhoto()
                        }
                    )
                    if (hasPhoto) {
                        DropdownMenuItem(
                            leadingIcon = { AltisIcon(AltisIconType.Close, palette.inkSecondary, size = 18.dp) },
                            text = { Text("Remove Photo", color = palette.inkSecondary) },
                            onClick = {
                                onMenuExpandedChange(false)
                                onRemovePhoto()
                            }
                        )
                    }
                    DropdownMenuItem(
                        leadingIcon = { AltisIcon(AltisIconType.Edit, palette.inkPrimary, size = 18.dp) },
                        text = { Text("Edit Recipe", color = palette.inkPrimary) },
                        onClick = {
                            onMenuExpandedChange(false)
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { AltisIcon(AltisIconType.Cook, palette.inkPrimary, size = 18.dp) },
                        text = { Text("Cook Mode", color = palette.inkPrimary) },
                        onClick = {
                            onMenuExpandedChange(false)
                            onOpenCookMode()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            AltisIcon(
                                if (isSaved) AltisIconType.Check else AltisIconType.Backup,
                                palette.inkPrimary,
                                size = 18.dp
                            )
                        },
                        text = { Text(if (isSaved) "Update in Recipes" else "Save to Recipes", color = palette.inkPrimary) },
                        onClick = {
                            onMenuExpandedChange(false)
                            onSaveToRecipes()
                        }
                    )
                    if (onDelete != null) {
                        HorizontalDivider(color = palette.hairline)
                        DropdownMenuItem(
                            leadingIcon = { AltisIcon(AltisIconType.Delete, palette.negative, size = 18.dp) },
                            text = { Text("Delete Recipe", color = palette.negative) },
                            onClick = {
                                onMenuExpandedChange(false)
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SquareIconButton(
    icon: AltisIconType,
    onClick: () -> Unit
) {
    val palette = LocalAltisPalette.current
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AltisIcon(type = icon, tint = palette.inkPrimary, size = 18.dp)
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: AltisIconType,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) palette.accent else palette.card,
        border = if (highlighted) null else BorderStroke(1.dp, palette.hairline),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AltisIcon(
                type = icon,
                tint = if (highlighted) palette.onAccent else palette.inkPrimary,
                size = 16.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) palette.onAccent else palette.inkPrimary
            )
        }
    }
}

@Composable
private fun SegmentedPillSwitcher(
    selected: DetailSegment,
    onSelect: (DetailSegment) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.raised)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            DetailSegment.entries.forEach { segment ->
                val active = segment == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) palette.accent else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(segment) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = segment.name,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (active) palette.onAccent else palette.inkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScaleStepperPill(
    scale: Double,
    onScaleChange: (Double) -> Unit
) {
    val palette = LocalAltisPalette.current
    val currentIndex = ScaleSteps.indexOfFirst { it == scale }.takeIf { it >= 0 } ?: 1
    val label = if (scale % 1.0 == 0.0) "${scale.toInt()}x" else "${scale}x"

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.raised.copy(alpha = 0.85f))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.card,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = currentIndex > 0) {
                    onScaleChange(ScaleSteps[(currentIndex - 1).coerceAtLeast(0)])
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                AltisIcon(
                    type = AltisIconType.Minus,
                    tint = if (currentIndex > 0) palette.inkPrimary else palette.inkMuted,
                    size = 15.dp
                )
            }
        }

        Text(
            text = label,
            style = AltisMonoFigure.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            color = palette.inkPrimary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.card,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = currentIndex < ScaleSteps.lastIndex) {
                    onScaleChange(ScaleSteps[(currentIndex + 1).coerceAtMost(ScaleSteps.lastIndex)])
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                AltisIcon(
                    type = AltisIconType.Plus,
                    tint = if (currentIndex < ScaleSteps.lastIndex) palette.inkPrimary else palette.inkMuted,
                    size = 15.dp
                )
            }
        }
    }
}

@Composable
private fun NutritionCard(
    recipe: ParsedRecipe,
    scale: Double,
    hasActiveKey: Boolean,
    estimatingMacros: Boolean,
    onEstimateNutrition: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "Nutrition",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.inkPrimary
                    )
                    Text(
                        text = "estimate",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                }

                if (recipe.nutrition != null && hasActiveKey && !estimatingMacros) {
                    Text(
                        text = "Refresh",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEstimateNutrition)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (recipe.nutrition != null) {
                MacroBreakdownSection(nutrition = recipe.nutrition, scale = scale)
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.page.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (hasActiveKey) {
                                "Estimate calories and macros from this recipe's ingredients using your saved AI key."
                            } else {
                                "Add your own API key in Settings to estimate calories and macros."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )

                        Button(
                            onClick = if (hasActiveKey) onEstimateNutrition else onOpenSettings,
                            enabled = !estimatingMacros,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            if (estimatingMacros) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.onAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Estimating...")
                            } else {
                                AltisIcon(AltisIconType.Sparkle, palette.onAccent, size = 16.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (hasActiveKey) "Estimate nutrition" else "Configure AI key")
                            }
                        }
                    }
                }
            }
        }
    }
}

private val stopWords = setOf(
    "of", "in", "and", "or", "to", "for", "the", "a", "an", "with", "into", "fresh",
    "large", "small", "medium", "warm", "cold", "hot", "chopped", "minced", "diced",
    "sliced", "grated", "melted", "softened", "optional", "taste", "divided", "extra",
    "unsalted", "salted", "kosher", "instant", "bread", "all", "purpose", "whole"
)

private fun extractIngredientKeywords(ingredients: List<IngredientItem>): List<String> {
    val phrases = mutableSetOf<String>()
    ingredients.forEach { item ->
        val cleaned = item.name
            .substringBefore(",")
            .substringBefore("(")
            .trim()
            .lowercase()
        if (cleaned.length >= 3) {
            phrases += cleaned
            cleaned.split(Regex("""\s+"""))
                .filter { it.length >= 4 && it !in stopWords }
                .forEach { phrases += it }
        }
    }
    return phrases.sortedByDescending { it.length }
}

private val durationOrMeasureRegex = Regex(
    """\b\d+(?:\.\d+)?(?:\s*(?:-|–|to)\s*\d+(?:\.\d+)?)?\s*(?:hours?|hrs?|hr|minutes?|mins?|min|seconds?|secs?|sec|tbsp|tbsps|tsp|tsps|cups?|g|kg|ml|oz|lb|inch|inches|°[cf]|c|f)\b|\b\d+/\d+\s*(?:inch|tsp|tbsp|cup)\b""",
    RegexOption.IGNORE_CASE
)

private fun highlightStepText(
    step: String,
    ingredientKeywords: List<String>,
    defaultColor: Color,
    highlightColor: Color
): AnnotatedString {
    val spans = mutableListOf<Triple<IntRange, Color, FontWeight>>()

    durationOrMeasureRegex.findAll(step).forEach { match ->
        spans += Triple(match.range, defaultColor, FontWeight.SemiBold)
    }

    if (ingredientKeywords.isNotEmpty()) {
        val pattern = ingredientKeywords
            .take(40)
            .joinToString("|") { Regex.escape(it) }
        val regex = Regex("""\b($pattern)\b""", RegexOption.IGNORE_CASE)
        regex.findAll(step).forEach { match ->
            val overlaps = spans.any { (r, _, _) ->
                match.range.first <= r.last && match.range.last >= r.first
            }
            if (!overlaps) {
                spans += Triple(match.range, highlightColor, FontWeight.Medium)
            }
        }
    }

    return buildAnnotatedString {
        append(step)
        addStyle(SpanStyle(color = defaultColor), 0, step.length)
        spans.forEach { (range, color, weight) ->
            addStyle(
                SpanStyle(color = color, fontWeight = weight),
                range.first,
                (range.last + 1).coerceAtMost(step.length)
            )
        }
    }
}

private fun formatSummaryDuration(totalSeconds: Int): String {
    val totalMinutes = totalSeconds / 60
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}