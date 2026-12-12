package com.altis

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.altis.data.db.AltisDatabase
import com.altis.data.db.toEntity
import com.altis.data.db.toParsedRecipe
import com.altis.data.security.SecureKeyStore
import com.altis.domain.AiConfig
import com.altis.domain.AiEnhancer
import com.altis.domain.AiProvider
import com.altis.domain.CaptionFetcher
import com.altis.domain.OfflineRecipeParser
import com.altis.domain.ParsedRecipe
import com.altis.ui.CookModePane
import com.altis.ui.MacroBreakdownSection
import com.altis.ui.RecipeEditorCard
import com.altis.ui.VaultPane
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.AltisTheme
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AltisTab(val label: String) {
    Import("Import"),
    Vault("Vault"),
    Settings("Settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else {
            ""
        }

        setContent {
            AltisTheme {
                AltisApp(initialSharedText = shared)
            }
        }
    }
}

@Composable
fun AltisApp(initialSharedText: String) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val secureKeyStore = remember { SecureKeyStore(context) }
    val dao = remember { AltisDatabase.getInstance(context).recipeDao() }
    val savedRecipes by dao.observeAll().collectAsState(initial = emptyList())

    var activeTab by remember { mutableStateOf(AltisTab.Import) }
    var inputText by remember { mutableStateOf(initialSharedText) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var recipe by remember { mutableStateOf<ParsedRecipe?>(null) }
    var activeRecipeId by remember { mutableStateOf<Long?>(null) }
    var activeRecipeCreatedAt by remember { mutableStateOf<Long?>(null) }
    var scale by remember { mutableDoubleStateOf(1.0) }
    var loading by remember { mutableStateOf(false) }
    var estimatingMacros by remember { mutableStateOf(false) }
    var savedToVaultNote by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var isCookMode by remember { mutableStateOf(false) }

    var aiConfig by remember { mutableStateOf(secureKeyStore.readConfig()) }
    var hasActiveKey by remember { mutableStateOf(secureKeyStore.hasApiKey(aiConfig.provider)) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(activeTab, isCookMode) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        if (!isCookMode && activeTab == AltisTab.Settings) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add an API key for ${currentConfig.provider.label} in Settings"
                return@launch
            }
            loading = true
            statusError = null
            savedToVaultNote = false
            activeRecipeId = null
            activeRecipeCreatedAt = null
            isEditing = false

            AiEnhancer.extractRecipeFromVideoUri(context, key, currentConfig, uri)
                .onSuccess { extracted ->
                    recipe = extracted
                    scale = 1.0
                }
                .onFailure { err ->
                    statusError = err.message ?: "Video analysis failed"
                }
            loading = false
        }
    }

    fun extractFromCaption() {
        scope.launch {
            loading = true
            statusError = null
            savedToVaultNote = false
            activeRecipeId = null
            activeRecipeCreatedAt = null
            isEditing = false
            CaptionFetcher.extractCaptionOrText(inputText)
                .onSuccess { caption ->
                    recipe = OfflineRecipeParser.parse(caption)
                    scale = 1.0
                    if (inputText.trim().startsWith("http")) {
                        inputText = caption
                    }
                }
                .onFailure { err ->
                    statusError = "Could not fetch caption (${err.message}). Paste the caption text directly"
                }
            loading = false
        }
    }

    fun analyzeYouTubeVideo(youtubeUrl: String) {
        scope.launch {
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add a Gemini API key in Settings to analyze YouTube URLs"
                return@launch
            }
            loading = true
            statusError = null
            savedToVaultNote = false
            activeRecipeId = null
            activeRecipeCreatedAt = null
            isEditing = false

            AiEnhancer.extractRecipeFromYouTubeUrl(key, currentConfig, youtubeUrl)
                .onSuccess { extracted ->
                    recipe = extracted
                    scale = 1.0
                }
                .onFailure { err ->
                    statusError = err.message ?: "Video analysis failed"
                }
            loading = false
        }
    }

    fun estimateNutritionForCurrent() {
        val current = recipe ?: return
        scope.launch {
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add an API key for ${currentConfig.provider.label} in Settings"
                return@launch
            }
            estimatingMacros = true
            statusError = null
            AiEnhancer.estimateNutrition(key, currentConfig, current)
                .onSuccess { nutrition ->
                    val updated = current.copy(nutrition = nutrition)
                    recipe = updated
                    val existingId = activeRecipeId
                    if (existingId != null) {
                        dao.insert(
                            updated.toEntity(
                                id = existingId,
                                createdAt = activeRecipeCreatedAt ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
                .onFailure { err ->
                    statusError = err.message ?: "Nutrition estimate failed"
                }
            estimatingMacros = false
        }
    }

    val currentRecipe = recipe
    if (isCookMode && currentRecipe != null) {
        CookModePane(
            recipe = currentRecipe,
            scale = scale,
            onScaleChange = { scale = it },
            onExit = { isCookMode = false }
        )
        return
    }

    val detectedYouTubeUrl = remember(inputText) { AiEnhancer.extractYouTubeUrl(inputText) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.page
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Altis",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.inkPrimary
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.raised)
                        .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AltisTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) palette.card else palette.raised)
                                .clickable {
                                    activeTab = tab
                                    isEditing = false
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (selected) palette.inkPrimary else palette.inkSecondary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

            when (activeTab) {
                AltisTab.Settings -> {
                    SettingsPane(
                        currentConfig = aiConfig,
                        hasKeyForProvider = { provider -> secureKeyStore.hasApiKey(provider) },
                        readConfigForProvider = { provider -> secureKeyStore.readConfig(provider) },
                        onSaveProviderSettings = { updatedConfig, newRawKey ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    secureKeyStore.saveConfig(updatedConfig)
                                    if (newRawKey.isNotBlank()) {
                                        secureKeyStore.saveApiKey(updatedConfig.provider, newRawKey)
                                    }
                                }
                                aiConfig = secureKeyStore.readConfig(updatedConfig.provider)
                                hasActiveKey = secureKeyStore.hasApiKey(updatedConfig.provider)
                            }
                        },
                        onRemoveKey = { provider ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    secureKeyStore.clearApiKey(provider)
                                }
                                if (aiConfig.provider == provider) {
                                    hasActiveKey = false
                                }
                            }
                        }
                    )
                }

                AltisTab.Vault -> {
                    VaultPane(
                        recipes = savedRecipes,
                        onOpenRecipe = { entity ->
                            recipe = entity.toParsedRecipe()
                            activeRecipeId = entity.id
                            activeRecipeCreatedAt = entity.createdAt
                            scale = 1.0
                            savedToVaultNote = true
                            isEditing = false
                            activeTab = AltisTab.Import
                        },
                        onDeleteRecipe = { entity ->
                            scope.launch {
                                dao.delete(entity)
                                if (activeRecipeId == entity.id) {
                                    activeRecipeId = null
                                    activeRecipeCreatedAt = null
                                    savedToVaultNote = false
                                }
                            }
                        },
                        onImportRecipes = { imported ->
                            scope.launch { dao.insertAll(imported) }
                        }
                    )
                }

                AltisTab.Import -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item { Spacer(modifier = Modifier.height(4.dp)) }

                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.hairline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Caption or link",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.inkPrimary
                                    )
                                    OutlinedTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 4,
                                        shape = RoundedCornerShape(8.dp),
                                        placeholder = {
                                            Text(
                                                text = "Paste a reel link or recipe caption",
                                                color = palette.inkMuted
                                            )
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = palette.inkSecondary,
                                            unfocusedBorderColor = palette.hairline,
                                            focusedContainerColor = palette.page,
                                            unfocusedContainerColor = palette.page,
                                            focusedTextColor = palette.inkPrimary,
                                            unfocusedTextColor = palette.inkPrimary
                                        )
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { extractFromCaption() },
                                            enabled = !loading,
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = palette.accent,
                                                contentColor = palette.onAccent
                                            )
                                        ) {
                                            Text(if (loading) "Working" else "Extract")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                inputText = ""
                                                recipe = null
                                                activeRecipeId = null
                                                activeRecipeCreatedAt = null
                                                statusError = null
                                                savedToVaultNote = false
                                                isEditing = false
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, palette.hairline),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = palette.inkSecondary
                                            )
                                        ) {
                                            Text("Clear")
                                        }
                                    }

                                    if (hasActiveKey) {
                                        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (aiConfig.provider.supportsYouTubeUrl && detectedYouTubeUrl != null) {
                                                OutlinedButton(
                                                    onClick = { analyzeYouTubeVideo(detectedYouTubeUrl) },
                                                    enabled = !loading,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, palette.hairline),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = palette.inkPrimary
                                                    )
                                                ) {
                                                    Text("Analyze video URL")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { videoPickerLauncher.launch(arrayOf("video/*")) },
                                                enabled = !loading,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, palette.hairline),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = palette.inkSecondary
                                                )
                                            ) {
                                                Text("Analyze clip")
                                            }
                                        }
                                    }

                                    statusError?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.negative
                                        )
                                    }
                                }
                            }
                        }

                        currentRecipe?.let { parsed ->
                            item {
                                if (isEditing) {
                                    RecipeEditorCard(
                                        recipe = parsed,
                                        onSave = { updated ->
                                            recipe = updated
                                            isEditing = false
                                            val existingId = activeRecipeId
                                            if (existingId != null) {
                                                scope.launch {
                                                    dao.insert(
                                                        updated.toEntity(
                                                            id = existingId,
                                                            createdAt = activeRecipeCreatedAt
                                                                ?: System.currentTimeMillis()
                                                        )
                                                    )
                                                }
                                            } else {
                                                savedToVaultNote = false
                                            }
                                        },
                                        onCancel = { isEditing = false }
                                    )
                                } else {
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
                                            Text(
                                                text = parsed.title,
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = palette.inkPrimary
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = { isCookMode = true },
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = palette.accent,
                                                        contentColor = palette.onAccent
                                                    )
                                                ) {
                                                    Text("Cook")
                                                }
                                                OutlinedButton(
                                                    onClick = { isEditing = true },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, palette.hairline),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = palette.inkPrimary
                                                    )
                                                ) {
                                                    Text("Edit")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            val now = activeRecipeCreatedAt
                                                                ?: System.currentTimeMillis()
                                                            val insertedId = dao.insert(
                                                                parsed.toEntity(
                                                                    id = activeRecipeId ?: 0L,
                                                                    createdAt = now
                                                                )
                                                            )
                                                            activeRecipeId = insertedId
                                                            activeRecipeCreatedAt = now
                                                            savedToVaultNote = true
                                                        }
                                                    },
                                                    enabled = !savedToVaultNote,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, palette.hairline),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = palette.inkPrimary,
                                                        disabledContentColor = palette.inkMuted
                                                    )
                                                ) {
                                                    Text(if (savedToVaultNote) "Saved" else "Save")
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Scale",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.inkMuted
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    listOf(0.5, 1.0, 2.0, 3.0).forEach { factor ->
                                                        val selected = scale == factor
                                                        val label = if (factor == 0.5) "0.5x" else "${factor.toInt()}x"
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (selected) palette.accent else palette.raised)
                                                                .clickable { scale = factor }
                                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                        ) {
                                                            Text(
                                                                text = label,
                                                                style = AltisMonoFigure,
                                                                color = if (selected) palette.onAccent else palette.inkSecondary
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            if (parsed.nutrition != null) {
                                                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                                MacroBreakdownSection(
                                                    nutrition = parsed.nutrition,
                                                    scale = scale
                                                )
                                                if (hasActiveKey) {
                                                    Text(
                                                        text = if (estimatingMacros) "Updating nutrition" else "Recalculate nutrition",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = palette.inkMuted,
                                                        modifier = Modifier.clickable(enabled = !estimatingMacros) {
                                                            estimateNutritionForCurrent()
                                                        }
                                                    )
                                                }
                                            } else if (hasActiveKey) {
                                                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Nutrition",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = palette.inkMuted
                                                    )
                                                    OutlinedButton(
                                                        onClick = { estimateNutritionForCurrent() },
                                                        enabled = !estimatingMacros,
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, palette.hairline),
                                                        colors = ButtonDefaults.outlinedButtonColors(
                                                            contentColor = palette.inkPrimary
                                                        )
                                                    ) {
                                                        Text(if (estimatingMacros) "Estimating" else "Estimate macros")
                                                    }
                                                }
                                            }

                                            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

                                            Text(
                                                text = "Ingredients",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = palette.inkPrimary
                                            )

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                parsed.ingredients.forEachIndexed { idx, item ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 8.dp),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Text(
                                                            text = item.formattedQuantity(scale),
                                                            style = AltisMonoFigure,
                                                            color = palette.inkSecondary,
                                                            modifier = Modifier.width(84.dp)
                                                        )
                                                        Text(
                                                            text = item.name,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = palette.inkPrimary,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (idx < parsed.ingredients.lastIndex) {
                                                        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                                    }
                                                }
                                            }

                                            if (parsed.steps.isNotEmpty()) {
                                                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                                Text(
                                                    text = "Method",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = palette.inkPrimary
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    parsed.steps.forEachIndexed { index, step ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.Top
                                                        ) {
                                                            Text(
                                                                text = "${index + 1}.",
                                                                style = AltisMonoFigure,
                                                                color = palette.inkMuted,
                                                                modifier = Modifier.width(28.dp)
                                                            )
                                                            Text(
                                                                text = step,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = palette.inkPrimary,
                                                                modifier = Modifier.weight(1f)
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

                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPane(
    currentConfig: AiConfig,
    hasKeyForProvider: (AiProvider) -> Boolean,
    readConfigForProvider: (AiProvider) -> AiConfig,
    onSaveProviderSettings: (AiConfig, String) -> Unit,
    onRemoveKey: (AiProvider) -> Unit
) {
    val palette = LocalAltisPalette.current
    var selectedProvider by remember(currentConfig.provider) { mutableStateOf(currentConfig.provider) }
    var draftModel by remember(currentConfig.provider, currentConfig.model) {
        mutableStateOf(currentConfig.resolvedModel)
    }
    var draftEndpoint by remember(currentConfig.provider, currentConfig.customEndpoint) {
        mutableStateOf(currentConfig.resolvedEndpoint)
    }
    var draftKey by remember { mutableStateOf("") }
    var keyStored by remember(selectedProvider) { mutableStateOf(hasKeyForProvider(selectedProvider)) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    fun selectProvider(provider: AiProvider) {
        selectedProvider = provider
        val stored = readConfigForProvider(provider)
        draftModel = stored.resolvedModel
        draftEndpoint = stored.resolvedEndpoint
        draftKey = ""
        keyStored = hasKeyForProvider(provider)
        statusNote = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.hairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI provider",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = if (keyStored) "Stored in keystore" else "Not set",
                        style = AltisMonoFigure,
                        color = if (keyStored) palette.accent else palette.inkMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = selectedProvider == provider
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) palette.accent else palette.raised)
                                .clickable { selectProvider(provider) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = provider.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (selected) palette.onAccent else palette.inkSecondary
                            )
                        }
                    }
                }

                Text(
                    text = selectedProvider.capabilitySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )

                if (selectedProvider == AiProvider.CUSTOM) {
                    OutlinedTextField(
                        value = draftEndpoint,
                        onValueChange = {
                            draftEndpoint = it
                            statusNote = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        label = { Text("HTTPS endpoint URL") },
                        placeholder = {
                            Text(
                                text = AiProvider.CUSTOM.defaultEndpoint,
                                color = palette.inkMuted
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.inkSecondary,
                            unfocusedBorderColor = palette.hairline,
                            focusedContainerColor = palette.page,
                            unfocusedContainerColor = palette.page,
                            focusedTextColor = palette.inkPrimary,
                            unfocusedTextColor = palette.inkPrimary
                        )
                    )
                }

                OutlinedTextField(
                    value = draftModel,
                    onValueChange = {
                        draftModel = it
                        statusNote = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    label = { Text("Model") },
                    placeholder = {
                        Text(
                            text = selectedProvider.defaultModel,
                            color = palette.inkMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.inkSecondary,
                        unfocusedBorderColor = palette.hairline,
                        focusedContainerColor = palette.page,
                        unfocusedContainerColor = palette.page,
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary
                    )
                )

                OutlinedTextField(
                    value = draftKey,
                    onValueChange = {
                        draftKey = it
                        statusNote = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(8.dp),
                    label = { Text("API key") },
                    placeholder = {
                        Text(
                            text = if (keyStored) "Leave blank to keep stored key" else "Paste API key",
                            color = palette.inkMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.inkSecondary,
                        unfocusedBorderColor = palette.hairline,
                        focusedContainerColor = palette.page,
                        unfocusedContainerColor = palette.page,
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary
                    )
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val updated = AiConfig(
                                provider = selectedProvider,
                                model = draftModel.trim().ifBlank { selectedProvider.defaultModel },
                                customEndpoint = draftEndpoint.trim().ifBlank { selectedProvider.defaultEndpoint }
                            )
                            onSaveProviderSettings(updated, draftKey)
                            if (draftKey.isNotBlank()) {
                                keyStored = true
                                draftKey = ""
                                statusNote = "Encrypted on device"
                            } else {
                                statusNote = "Provider updated"
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Text("Save")
                    }
                    if (keyStored) {
                        OutlinedButton(
                            onClick = {
                                draftKey = ""
                                onRemoveKey(selectedProvider)
                                keyStored = false
                                statusNote = "Key removed"
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.hairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = palette.inkSecondary
                            )
                        ) {
                            Text("Remove key")
                        }
                    }
                    statusNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.hairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Privacy guarantees",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Text(
                    text = "Each provider key is encrypted separately with AES-256-GCM inside Android Keystore and excluded from cloud backups, ADB backups, and Vault JSON exports. Keys are never sent to any other provider or third-party server, and HTTPS is enforced on all requests. Screenshots are blocked on this screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
            }
        }
    }
}

