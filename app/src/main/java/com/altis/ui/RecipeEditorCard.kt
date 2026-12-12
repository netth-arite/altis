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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    var draftIngredients by remember(recipe) {
        mutableStateOf(
            recipe.ingredients.joinToString("\n") { item ->
                val qty = item.formattedQuantity(1.0)
                if (qty == "—") item.name else "$qty ${item.name}"
            }
        )
    }
    var draftSteps by remember(recipe) {
        mutableStateOf(recipe.steps.joinToString("\n"))
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.inkSecondary,
        unfocusedBorderColor = palette.hairline,
        focusedContainerColor = palette.page,
        unfocusedContainerColor = palette.page,
        focusedTextColor = palette.inkPrimary,
        unfocusedTextColor = palette.inkPrimary
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit recipe",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Text(
                    text = "Base 1x values",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }

            OutlinedTextField(
                value = draftTitle,
                onValueChange = { draftTitle = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                label = { Text("Title") },
                colors = fieldColors
            )

            OutlinedTextField(
                value = draftIngredients,
                onValueChange = { draftIngredients = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                shape = RoundedCornerShape(8.dp),
                label = { Text("Ingredients (one per line)") },
                colors = fieldColors
            )

            OutlinedTextField(
                value = draftSteps,
                onValueChange = { draftSteps = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                shape = RoundedCornerShape(8.dp),
                label = { Text("Method (one step per line)") },
                colors = fieldColors
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val cleanedTitle = draftTitle.trim().ifBlank { "Untitled recipe" }
                        val parsedIngredients = draftIngredients
                            .replace("\r\n", "\n")
                            .lines()
                            .map { it.trim().removePrefix("-").removePrefix("•").removePrefix("*").trim() }
                            .filter { it.isNotBlank() }
                            .map(IngredientScaler::parseLine)
                        val parsedSteps = draftSteps
                            .replace("\r\n", "\n")
                            .lines()
                            .map { it.trim() }
                            .filter { it.isNotBlank() }

                        onSave(
                            recipe.copy(
                                title = cleanedTitle,
                                ingredients = parsedIngredients,
                                steps = parsedSteps
                            )
                        )
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    )
                ) {
                    Text("Save changes")
                }
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = palette.inkSecondary
                    )
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

