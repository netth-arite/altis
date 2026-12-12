package com.altis.ui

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.altis.data.RecipeBackup
import com.altis.data.db.RecipeEntity
import com.altis.data.db.toParsedRecipe
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultPane(
    recipes: List<RecipeEntity>,
    onOpenRecipe: (RecipeEntity) -> Unit,
    onDeleteRecipe: (RecipeEntity) -> Unit,
    onImportBackup: (List<RecipeEntity>) -> Unit,
    onAddClick: () -> Unit
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var backupMenuExpanded by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = RecipeBackup.toJson(recipes)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open export file.")
                }
            }
            statusText = result.fold(
                onSuccess = { "Exported ${recipes.size} recipes." },
                onFailure = { it.message ?: "Export failed." }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Could not read backup file.")
                    RecipeBackup.fromJson(text)
                }
            }
            result.onSuccess { imported ->
                onImportBackup(imported)
                statusText = "Imported ${imported.size} recipes."
            }.onFailure { err ->
                statusText = err.message ?: "Invalid backup JSON."
            }
        }
    }

    val filtered = remember(recipes, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) {
            recipes
        } else {
            recipes.filter {
                it.title.lowercase().contains(q) ||
                    it.ingredientsJson.lowercase().contains(q) ||
                    (it.sourceHandle?.lowercase()?.contains(q) == true)
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 12.dp,
            bottom = 112.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Altis",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = palette.accent
                )

                Box {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.hairline),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { backupMenuExpanded = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AltisIcon(
                                type = AltisIconType.Backup,
                                tint = palette.inkPrimary,
                                size = 19.dp
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = backupMenuExpanded,
                        onDismissRequest = { backupMenuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = palette.card
                    ) {
                        DropdownMenuItem(
                            text = { Text("Export recipes JSON", color = palette.inkPrimary) },
                            enabled = recipes.isNotEmpty(),
                            onClick = {
                                backupMenuExpanded = false
                                exportLauncher.launch("altis-recipes-backup.json")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import backup JSON", color = palette.inkPrimary) },
                            onClick = {
                                backupMenuExpanded = false
                                importLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(2) }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AltisIcon(
                        type = AltisIconType.Search,
                        tint = palette.inkMuted,
                        size = 18.dp
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search saved recipes...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.inkMuted
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.inkPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        AltisIcon(
                            type = AltisIconType.Close,
                            tint = palette.inkMuted,
                            size = 16.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { query = "" }
                        )
                    }
                }
            }
        }

        if (statusText != null) {
            item(span = { GridItemSpan(2) }) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = palette.accent,
                            modifier = Modifier.clickable { statusText = null }
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Recipes",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.inkPrimary
                )
                if (recipes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.raised
                    ) {
                        Text(
                            text = "${filtered.size} saved",
                            style = AltisMonoFigure,
                            color = palette.inkSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (recipes.isEmpty()) "No saved recipes yet" else "No matching recipes",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.inkPrimary
                        )
                        Text(
                            text = if (recipes.isEmpty()) {
                                "Tap the + button below to paste a Reel link or caption, or share directly from Instagram."
                            } else {
                                "Try a different title, ingredient, or creator name."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        if (recipes.isEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onAddClick,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = palette.onAccent
                                )
                            ) {
                                Text("Add first recipe")
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { entity ->
                val parsed = remember(entity.id, entity.ingredientsJson, entity.stepsJson) {
                    entity.toParsedRecipe()
                }
                RecipeGridCard(
                    entity = entity,
                    ingredientCount = parsed.ingredients.size,
                    onClick = { onOpenRecipe(entity) }
                )
            }
        }
    }
}

@Composable
private fun RecipeGridCard(
    entity: RecipeEntity,
    ingredientCount: Int,
    onClick: () -> Unit
) {
    val palette = LocalAltisPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.05f)
                    .background(palette.raised)
            ) {
                RemoteRecipeImage(
                    imageUrl = entity.imageUrl,
                    title = entity.title,
                    subtitleBadge = "$ingredientCount items",
                    modifier = Modifier.fillMaxSize()
                )
                if (entity.calories != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.card.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "${entity.calories} kcal",
                            style = AltisMonoFigure.copy(fontSize = 11.sp),
                            color = palette.inkPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp
                    ),
                    color = palette.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entity.sourceHandle?.takeIf { it.isNotBlank() }
                        ?: "$ingredientCount ingredients",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}