package com.altis.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
    onImportRecipes: (List<RecipeEntity>) -> Unit
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = RecipeBackup.toJson(recipes)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open file")
                }
            }
            statusText = if (result.isSuccess) "Exported ${recipes.size} recipes" else "Export failed"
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
                        ?: error("Could not read file")
                    RecipeBackup.fromJson(text)
                }
            }
            result.onSuccess { imported ->
                onImportRecipes(imported)
                statusText = "Imported ${imported.size} recipes"
            }.onFailure {
                statusText = "Invalid backup file"
            }
        }
    }

    val filtered = remember(recipes, query) {
        if (query.isBlank()) recipes
        else recipes.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.rawCaption.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${recipes.size} saved",
                    style = AltisMonoFigure,
                    color = palette.inkMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json")) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Text("Import", color = palette.inkSecondary)
                    }
                    OutlinedButton(
                        onClick = { exportLauncher.launch("altis-recipes.json") },
                        enabled = recipes.isNotEmpty(),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Text("Export", color = palette.inkSecondary)
                    }
                }
            }
        }

        statusText?.let { msg ->
            item {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                placeholder = { Text("Search", color = palette.inkMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.inkSecondary,
                    unfocusedBorderColor = palette.hairline,
                    focusedContainerColor = palette.card,
                    unfocusedContainerColor = palette.card,
                    focusedTextColor = palette.inkPrimary,
                    unfocusedTextColor = palette.inkPrimary
                )
            )
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Text(
                        text = if (recipes.isEmpty()) "No saved recipes yet" else "No matching recipes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.inkMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entity ->
                val parsed = remember(entity.id, entity.ingredientsJson) { entity.toParsedRecipe() }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRecipe(entity) }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = entity.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Remove",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted,
                                modifier = Modifier
                                    .clickable { onDeleteRecipe(entity) }
                                    .padding(start = 12.dp)
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = "${parsed.ingredients.size} ingredients",
                                style = AltisMonoFigure,
                                color = palette.inkSecondary
                            )
                            Text(
                                text = "${parsed.steps.size} steps",
                                style = AltisMonoFigure,
                                color = palette.inkSecondary
                            )
                            entity.calories?.let { cal ->
                                Text(
                                    text = "$cal kcal",
                                    style = AltisMonoFigure,
                                    color = palette.accent
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

