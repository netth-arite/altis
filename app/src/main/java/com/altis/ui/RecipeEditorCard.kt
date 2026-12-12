package com.altis.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.altis.domain.IngredientScaler
import com.altis.domain.ParsedRecipe
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.launch

@Composable
fun RecipeEditorCard(
    recipe: ParsedRecipe,
    onSave: (ParsedRecipe) -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var draftTitle by remember(recipe) { mutableStateOf(recipe.title) }
    var draftHandle by remember(recipe) { mutableStateOf(recipe.sourceHandle.orEmpty()) }
    var draftImageUrl by remember(recipe) { mutableStateOf(recipe.imageUrl.orEmpty()) }
    var photoStatus by remember { mutableStateOf<String?>(null) }
    var draftIngredients by remember(recipe) {
        mutableStateOf(
            recipe.ingredients.joinToString("\n") { item ->
                val qty = item.formattedQuantity(1.0)
                if (qty.isBlank() || qty == "—") item.name else "$qty ${item.name}"
            }
        )
    }
    var draftSteps by remember(recipe) {
        mutableStateOf(recipe.steps.joinToString("\n"))
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            photoStatus = null
            RecipePhotoStorage.savePickedPhoto(context, uri)
                .onSuccess { savedPath ->
                    draftImageUrl = savedPath
                }
                .onFailure { err ->
                    photoStatus = err.message ?: "Could not load selected image."
                }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.hairline,
        focusedContainerColor = palette.page.copy(alpha = 0.55f),
        unfocusedContainerColor = palette.page.copy(alpha = 0.4f),
        focusedTextColor = palette.inkPrimary,
        unfocusedTextColor = palette.inkPrimary,
        cursorColor = palette.accent
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = "Edit recipe",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.inkPrimary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cover Photo", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)

                if (draftImageUrl.isNotBlank()) {
                    RemoteRecipeImage(
                        imageUrl = draftImageUrl,
                        title = draftTitle.ifBlank { "Recipe" },
                        subtitleBadge = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { photoPicker.launch("image/*") },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.accent),
                        modifier = Modifier.weight(1f)
                    ) {
                        AltisIcon(AltisIconType.Photo, palette.accent, size = 16.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (draftImageUrl.isBlank()) "Pick from gallery" else "Change photo",
                            color = palette.accent
                        )
                    }

                    if (draftImageUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { draftImageUrl = "" },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.negative.copy(alpha = 0.45f))
                        ) {
                            Text("Remove", color = palette.negative)
                        }
                    }
                }

                if (photoStatus != null) {
                    Text(
                        text = photoStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.negative
                    )
                }

                OutlinedTextField(
                    value = if (draftImageUrl.startsWith("file://")) "" else draftImageUrl,
                    onValueChange = { draftImageUrl = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = if (draftImageUrl.startsWith("file://")) {
                                "Using gallery photo (paste URL to replace)"
                            } else {
                                "Or paste an image URL (https://...)"
                            },
                            color = palette.inkMuted
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Title", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Creator / Source (optional)", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                OutlinedTextField(
                    value = draftHandle,
                    onValueChange = { draftHandle = it },
                    singleLine = true,
                    placeholder = { Text("e.g. happy_biscuit", color = palette.inkMuted) },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ingredients (one per line)", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                OutlinedTextField(
                    value = draftIngredients,
                    onValueChange = { draftIngredients = it },
                    minLines = 5,
                    maxLines = 12,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Directions (one step per line)", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                OutlinedTextField(
                    value = draftSteps,
                    onValueChange = { draftSteps = it },
                    minLines = 5,
                    maxLines = 12,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val cleanedTitle = draftTitle.trim().ifBlank { "Untitled recipe" }
                        val parsedIngredients = draftIngredients
                            .split("\n")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .map { IngredientScaler.parseLine(it) }
                        val parsedSteps = draftSteps
                            .split("\n")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }

                        onSave(
                            recipe.copy(
                                title = cleanedTitle,
                                ingredients = parsedIngredients,
                                steps = parsedSteps,
                                sourceHandle = draftHandle.trim().ifBlank { null },
                                imageUrl = draftImageUrl.trim().ifBlank { null }
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save changes")
                }

                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", color = palette.inkPrimary)
                }
            }
        }
    }
}