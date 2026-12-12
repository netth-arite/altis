package com.altis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.altis.domain.IngredientScaler
import com.altis.domain.ParsedRecipe
import com.altis.ui.theme.LocalAltisPalette

@Composable
fun RecipeEditorCard(
    recipe: ParsedRecipe,
    onSave: (ParsedRecipe) -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalAltisPalette.current

    var draftTitle by remember(recipe) { mutableStateOf(recipe.title) }
    var draftHandle by remember(recipe) { mutableStateOf(recipe.sourceHandle.orEmpty()) }
    var draftImageUrl by remember(recipe) { mutableStateOf(recipe.imageUrl.orEmpty()) }
    var draftIngredients by remember(recipe) {
        mutableStateOf(
            recipe.ingredients.joinToString("\n") { item ->
                val qty = item.formattedQuantity(1.0)
                if (qty.isBlank()) item.name else "$qty ${item.name}"
            }
        )
    }
    var draftSteps by remember(recipe) {
        mutableStateOf(recipe.steps.joinToString("\n"))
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
        shape = RoundedCornerShape(22.dp),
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
                Text("Cover Photo URL (optional)", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                OutlinedTextField(
                    value = draftImageUrl,
                    onValueChange = { draftImageUrl = it },
                    singleLine = true,
                    placeholder = { Text("https://...", color = palette.inkMuted) },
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
                    shape = RoundedCornerShape(24.dp),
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
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", color = palette.inkPrimary)
                }
            }
        }
    }
}