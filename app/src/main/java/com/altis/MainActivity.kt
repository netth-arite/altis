package com.altis

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.altis.ui.AltisIcon
import com.altis.ui.AltisIconType
import com.altis.ui.CookModePane
import com.altis.ui.RecipeDetailPane
import com.altis.ui.RecipeEditorCard
import com.altis.ui.VaultPane
import com.altis.ui.theme.AltisTheme
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AltisTab(val label: String) {
    Recipes("Recipes"),
    Settings("Settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AltisApp(initialSharedText: String) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    val secureKeyStore = remember { SecureKeyStore(context) }
    val dao = remember { AltisDatabase.getInstance(context).recipeDao() }
    val savedRecipes by dao.observeAll().collectAsState(initial = emptyList())

    var activeTab by remember { mutableStateOf(AltisTab.Recipes) }
    var inputText by remember { mutableStateOf(initialSharedText) }
    var showImportSheet by remember { mutableStateOf(initialSharedText.isNotBlank()) }
    var statusError by remember { mutableStateOf<String?>(null) }

    var recipe by remember { mutableStateOf<ParsedRecipe?>(null) }
    var activeRecipeId by remember { mutableStateOf<Long?>(null) }
    var activeRecipeCreatedAt by remember { mutableStateOf<Long?>(null) }
    var scale by remember { mutableDoubleStateOf(1.0) }

    var loading by remember { mutableStateOf(false) }
    var estimatingMacros by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var isCookMode by remember { mutableStateOf(false) }

    var aiConfig by remember { mutableStateOf(secureKeyStore.readConfig()) }
    var hasActiveKey by remember { mutableStateOf(secureKeyStore.hasApiKey(aiConfig.provider)) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(activeTab, recipe, isCookMode) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val onSettings = activeTab == AltisTab.Settings && recipe == null && !isCookMode
        if (onSettings) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            statusError = null
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add an API key for ${currentConfig.provider.label} in Settings first."
                loading = false
                return@launch
            }
            val result = AiEnhancer.extractRecipeFromVideoUri(
                context = context,
                videoUri = uri,
                apiKey = key,
                config = currentConfig
            )
            result.onSuccess { parsed ->
                recipe = parsed
                activeRecipeId = null
                activeRecipeCreatedAt = null
                scale = 1.0
                isEditing = false
                showImportSheet = false
            }.onFailure { err ->
                statusError = err.message ?: "Video analysis failed."
            }
            loading = false
        }
    }

    fun extractFromCaption() {
        scope.launch {
            loading = true
            statusError = null
            val fetched = CaptionFetcher.extractCaptionWithMetadata(inputText)
            fetched.onSuccess { data ->
                recipe = OfflineRecipeParser.parse(
                    caption = data.caption,
                    imageUrl = data.imageUrl,
                    sourceHandle = data.sourceHandle
                )
                activeRecipeId = null
                activeRecipeCreatedAt = null
                scale = 1.0
                isEditing = false
                showImportSheet = false
                inputText = ""
            }.onFailure { err ->
                statusError = err.message ?: "Could not extract recipe."
            }
            loading = false
        }
    }

    fun analyzeYouTubeVideo(youtubeUrl: String) {
        scope.launch {
            loading = true
            statusError = null
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add a ${currentConfig.provider.label} API key in Settings first."
                loading = false
                return@launch
            }
            val result = AiEnhancer.extractRecipeFromYouTubeUrl(
                youtubeUrl = youtubeUrl,
                apiKey = key,
                config = currentConfig
            )
            result.onSuccess { parsed ->
                val ytMeta = CaptionFetcher.extractCaptionWithMetadata(youtubeUrl).getOrNull()
                recipe = parsed.copy(
                    imageUrl = parsed.imageUrl ?: ytMeta?.imageUrl,
                    sourceHandle = parsed.sourceHandle ?: ytMeta?.sourceHandle
                )
                activeRecipeId = null
                activeRecipeCreatedAt = null
                scale = 1.0
                isEditing = false
                showImportSheet = false
                inputText = ""
            }.onFailure { err ->
                statusError = err.message ?: "YouTube video analysis failed."
            }
            loading = false
        }
    }

    fun estimateNutritionForCurrent() {
        val current = recipe ?: return
        scope.launch {
            estimatingMacros = true
            statusError = null
            val currentConfig = aiConfig
            val key = withContext(Dispatchers.IO) {
                secureKeyStore.readApiKey(currentConfig.provider)
            }
            if (key.isNullOrBlank()) {
                statusError = "Add an API key in Settings to estimate nutrition."
                estimatingMacros = false
                return@launch
            }
            val result = AiEnhancer.estimateNutrition(
                recipe = current,
                apiKey = key,
                config = currentConfig
            )
            result.onSuccess { nutrition ->
                val updated = current.copy(nutrition = nutrition)
                recipe = updated
                val existingId = activeRecipeId
                if (existingId != null) {
                    val createdAt = activeRecipeCreatedAt ?: System.currentTimeMillis()
                    withContext(Dispatchers.IO) {
                        dao.insert(updated.toEntity(id = existingId, createdAt = createdAt))
                    }
                }
            }.onFailure { err ->
                statusError = err.message ?: "Nutrition estimate failed."
            }
            estimatingMacros = false
        }
    }

    fun saveCurrentToVault(target: ParsedRecipe? = recipe) {
        val current = target ?: return
        scope.launch {
            val now = activeRecipeCreatedAt ?: System.currentTimeMillis()
            val existingId = activeRecipeId ?: 0L
            val insertedId = withContext(Dispatchers.IO) {
                dao.insert(current.toEntity(id = existingId, createdAt = now))
            }
            activeRecipeId = if (existingId != 0L) existingId else insertedId
            activeRecipeCreatedAt = now
        }
    }

    BackHandler(enabled = isCookMode || isEditing || recipe != null) {
        when {
            isCookMode -> isCookMode = false
            isEditing -> isEditing = false
            recipe != null -> {
                recipe = null
                activeRecipeId = null
                activeRecipeCreatedAt = null
                statusError = null
            }
        }
    }

    val currentRecipe = recipe
    val detectedYouTubeUrl = remember(inputText) { AiEnhancer.extractYouTubeUrl(inputText) }

    when {
        isCookMode && currentRecipe != null -> {
            CookModePane(
                recipe = currentRecipe,
                scale = scale,
                onScaleChange = { scale = it },
                onExit = { isCookMode = false }
            )
        }

        isEditing && currentRecipe != null -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = palette.page
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    item {
                        RecipeEditorCard(
                            recipe = currentRecipe,
                            onSave = { edited ->
                                recipe = edited
                                isEditing = false
                                if (activeRecipeId != null) {
                                    saveCurrentToVault(edited)
                                }
                            },
                            onCancel = { isEditing = false }
                        )
                    }
                }
            }
        }

        currentRecipe != null -> {
            val matchingEntity = remember(savedRecipes, activeRecipeId) {
                activeRecipeId?.let { id -> savedRecipes.firstOrNull { it.id == id } }
            }
            RecipeDetailPane(
                recipe = currentRecipe,
                isSaved = activeRecipeId != null,
                scale = scale,
                hasActiveKey = hasActiveKey,
                estimatingMacros = estimatingMacros,
                statusError = statusError,
                onScaleChange = { scale = it },
                onBack = {
                    recipe = null
                    activeRecipeId = null
                    activeRecipeCreatedAt = null
                    statusError = null
                },
                onOpenCookMode = { isCookMode = true },
                onEdit = { isEditing = true },
                onSaveToVault = { saveCurrentToVault(currentRecipe) },
                onChangeImageUrl = { newImageUrl ->
                    val updated = currentRecipe.copy(imageUrl = newImageUrl)
                    recipe = updated
                    if (activeRecipeId != null) {
                        saveCurrentToVault(updated)
                    }
                },
                onDelete = matchingEntity?.let { entity ->
                    {
                        scope.launch {
                            withContext(Dispatchers.IO) { dao.delete(entity) }
                            recipe = null
                            activeRecipeId = null
                            activeRecipeCreatedAt = null
                            statusError = null
                        }
                    }
                },
                onEstimateNutrition = ::estimateNutritionForCurrent,
                onOpenSettings = {
                    recipe = null
                    activeRecipeId = null
                    activeRecipeCreatedAt = null
                    activeTab = AltisTab.Settings
                }
            )
        }

        else -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = palette.page
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (activeTab) {
                        AltisTab.Recipes -> {
                            VaultPane(
                                recipes = savedRecipes,
                                onOpenRecipe = { entity ->
                                    recipe = entity.toParsedRecipe()
                                    activeRecipeId = entity.id
                                    activeRecipeCreatedAt = entity.createdAt
                                    scale = 1.0
                                    statusError = null
                                },
                                onDeleteRecipe = { entity ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { dao.delete(entity) }
                                    }
                                },
                                onImportBackup = { imported ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { dao.insertAll(imported) }
                                    }
                                },
                                onAddClick = {
                                    statusError = null
                                    showImportSheet = true
                                }
                            )
                        }

                        AltisTab.Settings -> {
                            SettingsPane(
                                currentConfig = aiConfig,
                                readConfigForProvider = { secureKeyStore.readConfig(it) },
                                hasKeyForProvider = { secureKeyStore.hasApiKey(it) },
                                onSaveConfigAndKey = { updatedConfig, newRawKey ->
                                    secureKeyStore.saveConfig(updatedConfig)
                                    if (!newRawKey.isNullOrBlank()) {
                                        secureKeyStore.saveApiKey(updatedConfig.provider, newRawKey)
                                    }
                                    aiConfig = updatedConfig
                                    hasActiveKey = secureKeyStore.hasApiKey(updatedConfig.provider)
                                },
                                onClearKey = { provider ->
                                    secureKeyStore.clearApiKey(provider)
                                    if (aiConfig.provider == provider) {
                                        hasActiveKey = false
                                    }
                                }
                            )
                        }
                    }

                    FloatingBottomDock(
                        activeTab = activeTab,
                        onSelectTab = { activeTab = it },
                        onAddClick = {
                            statusError = null
                            showImportSheet = true
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }

    if (showImportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!loading) showImportSheet = false },
            sheetState = sheetState,
            containerColor = palette.card,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            ImportRecipeSheetContent(
                inputText = inputText,
                onInputChange = { inputText = it },
                loading = loading,
                statusError = statusError,
                detectedYouTubeUrl = detectedYouTubeUrl,
                canAnalyzeYouTube = hasActiveKey && aiConfig.provider.supportsYouTubeUrl,
                hasActiveKey = hasActiveKey,
                providerLabel = aiConfig.provider.label,
                onExtract = ::extractFromCaption,
                onClear = {
                    inputText = ""
                    statusError = null
                },
                onAnalyzeYouTube = { url -> analyzeYouTubeVideo(url) },
                onPickVideo = { videoPickerLauncher.launch("video/*") }
            )
        }
    }
}

@Composable
private fun FloatingBottomDock(
    activeTab: AltisTab,
    onSelectTab: (AltisTab) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = palette.card,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, palette.hairline),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AltisTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val iconType = when (tab) {
                        AltisTab.Recipes -> AltisIconType.Home
                        AltisTab.Settings -> AltisIconType.Settings
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (selected) palette.raised else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AltisIcon(
                            type = iconType,
                            tint = if (selected) palette.accent else palette.inkMuted,
                            size = 20.dp
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) palette.accent else palette.inkMuted
                        )
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = palette.accent,
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .clickable(onClick = onAddClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AltisIcon(
                    type = AltisIconType.Plus,
                    tint = palette.onAccent,
                    size = 24.dp,
                    strokeWidth = 2.2.dp
                )
            }
        }
    }
}

@Composable
private fun ImportRecipeSheetContent(
    inputText: String,
    onInputChange: (String) -> Unit,
    loading: Boolean,
    statusError: String?,
    detectedYouTubeUrl: String?,
    canAnalyzeYouTube: Boolean,
    hasActiveKey: Boolean,
    providerLabel: String,
    onExtract: () -> Unit,
    onClear: () -> Unit,
    onAnalyzeYouTube: (String) -> Unit,
    onPickVideo: () -> Unit
) {
    val palette = LocalAltisPalette.current
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.hairline,
        focusedContainerColor = palette.page.copy(alpha = 0.55f),
        unfocusedContainerColor = palette.page.copy(alpha = 0.45f),
        focusedTextColor = palette.inkPrimary,
        unfocusedTextColor = palette.inkPrimary,
        cursorColor = palette.accent
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Import recipe",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.inkPrimary
        )

        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChange,
            placeholder = {
                Text(
                    text = "Paste a Reel link, YouTube URL, or recipe caption",
                    color = palette.inkMuted
                )
            },
            minLines = 4,
            maxLines = 8,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        if (statusError != null) {
            Text(
                text = statusError,
                style = MaterialTheme.typography.bodySmall,
                color = palette.negative
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onExtract,
                enabled = !loading && inputText.isNotBlank(),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier.weight(1f)
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.onAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Extracting...")
                } else {
                    Text("Extract recipe")
                }
            }

            OutlinedButton(
                onClick = onClear,
                enabled = !loading && inputText.isNotBlank(),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, palette.hairline)
            ) {
                Text("Clear", color = palette.inkPrimary)
            }
        }

        if (detectedYouTubeUrl != null && canAnalyzeYouTube) {
            OutlinedButton(
                onClick = { onAnalyzeYouTube(detectedYouTubeUrl) },
                enabled = !loading,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, palette.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                AltisIcon(AltisIconType.Sparkle, palette.accent, size = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Analyze YouTube video ($providerLabel)", color = palette.accent)
            }
        }

        if (hasActiveKey) {
            OutlinedButton(
                onClick = onPickVideo,
                enabled = !loading,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                AltisIcon(AltisIconType.Sparkle, palette.inkPrimary, size = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Extract from saved video ($providerLabel)", color = palette.inkPrimary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPane(
    currentConfig: AiConfig,
    readConfigForProvider: (AiProvider) -> AiConfig,
    hasKeyForProvider: (AiProvider) -> Boolean,
    onSaveConfigAndKey: (AiConfig, String?) -> Unit,
    onClearKey: (AiProvider) -> Unit
) {
    val palette = LocalAltisPalette.current

    var selectedProvider by remember(currentConfig.provider) { mutableStateOf(currentConfig.provider) }
    var draftModel by remember(currentConfig.provider, currentConfig.model) {
        mutableStateOf(currentConfig.model)
    }
    var draftEndpoint by remember(currentConfig.provider, currentConfig.customEndpoint) {
        mutableStateOf(currentConfig.customEndpoint)
    }
    var draftKey by remember { mutableStateOf("") }
    var keyStored by remember(selectedProvider) { mutableStateOf(hasKeyForProvider(selectedProvider)) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    fun selectProvider(provider: AiProvider) {
        selectedProvider = provider
        val stored = readConfigForProvider(provider)
        draftModel = stored.model
        draftEndpoint = stored.customEndpoint
        draftKey = ""
        keyStored = hasKeyForProvider(provider)
        statusNote = null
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.inkPrimary
                )
                Text(
                    text = "Optional BYOK AI settings. Core recipe extraction works locally with no API key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "AI Provider",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.inkPrimary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiProvider.entries.forEach { provider ->
                            val selected = selectedProvider == provider
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) palette.accent else palette.raised)
                                    .clickable { selectProvider(provider) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = provider.label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selected) palette.onAccent else palette.inkPrimary
                                )
                            }
                        }
                    }

                    Text(
                        text = selectedProvider.capabilitySummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Model", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                        OutlinedTextField(
                            value = draftModel,
                            onValueChange = { draftModel = it },
                            singleLine = true,
                            placeholder = { Text(selectedProvider.defaultModel, color = palette.inkMuted) },
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (selectedProvider.defaultEndpoint.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Endpoint URL", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                            OutlinedTextField(
                                value = draftEndpoint,
                                onValueChange = { draftEndpoint = it },
                                singleLine = true,
                                placeholder = { Text(selectedProvider.defaultEndpoint, color = palette.inkMuted) },
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (keyStored) "API Key (encrypted on device)" else "API Key",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        OutlinedTextField(
                            value = draftKey,
                            onValueChange = { draftKey = it },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            placeholder = {
                                Text(
                                    text = if (keyStored) "Saved securely — paste to replace" else "Paste API key",
                                    color = palette.inkMuted
                                )
                            },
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
                                val updated = AiConfig(
                                    provider = selectedProvider,
                                    model = draftModel.trim(),
                                    customEndpoint = draftEndpoint.trim()
                                )
                                onSaveConfigAndKey(updated, draftKey.trim().ifBlank { null })
                                if (draftKey.isNotBlank()) {
                                    keyStored = true
                                    draftKey = ""
                                }
                                statusNote = "Saved ${selectedProvider.label} settings."
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save")
                        }

                        if (keyStored) {
                            OutlinedButton(
                                onClick = {
                                    onClearKey(selectedProvider)
                                    keyStored = false
                                    draftKey = ""
                                    statusNote = "Cleared ${selectedProvider.label} key."
                                },
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, palette.negative.copy(alpha = 0.5f))
                            ) {
                                Text("Clear key", color = palette.negative)
                            }
                        }
                    }

                    if (statusNote != null) {
                        Text(
                            text = statusNote.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accent
                        )
                    }
                }
            }
        }
    }
}