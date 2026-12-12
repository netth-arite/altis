package com.altis.ui

import android.app.Activity
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.WindowManager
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.altis.domain.ParsedRecipe
import com.altis.domain.StepTimerParser
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.delay

private data class StepTimerState(
    val id: String,
    val title: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val running: Boolean,
    val finished: Boolean
)

@Composable
fun CookModePane(
    recipe: ParsedRecipe,
    scale: Double,
    onScaleChange: (Double) -> Unit,
    onExit: () -> Unit
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var checkedIngredients by remember(recipe) { mutableStateOf(emptySet<Int>()) }
    var completedSteps by remember(recipe) { mutableStateOf(emptySet<Int>()) }
    var timers by remember(recipe) { mutableStateOf(emptyMap<String, StepTimerState>()) }

    val hasRunningTimer = timers.values.any { it.running }

    LaunchedEffect(hasRunningTimer) {
        while (hasRunningTimer) {
            delay(1000L)
            var justFinished = false
            timers = timers.mapValues { (_, timer) ->
                if (!timer.running) {
                    timer
                } else if (timer.remainingSeconds <= 1) {
                    justFinished = true
                    timer.copy(
                        remainingSeconds = 0,
                        running = false,
                        finished = true
                    )
                } else {
                    timer.copy(remainingSeconds = timer.remainingSeconds - 1)
                }
            }
            if (justFinished) {
                playTimerChime()
            }
        }
    }

    fun startOrToggleTimer(id: String, stepNumber: Int, label: String, seconds: Int) {
        val existing = timers[id]
        timers = if (existing == null) {
            timers + (
                id to StepTimerState(
                    id = id,
                    title = "Step $stepNumber · $label",
                    totalSeconds = seconds,
                    remainingSeconds = seconds,
                    running = true,
                    finished = false
                )
            )
        } else if (existing.finished) {
            timers + (
                id to existing.copy(
                    remainingSeconds = existing.totalSeconds,
                    running = true,
                    finished = false
                )
            )
        } else {
            timers + (id to existing.copy(running = !existing.running))
        }
    }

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
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Cook mode · Screen awake",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.accent
                    )
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.inkPrimary
                    )
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Text("Done", color = palette.inkPrimary)
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Spacer(modifier = Modifier.height(2.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Batch scale",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.5, 1.0, 2.0, 3.0).forEach { factor ->
                                val selected = scale == factor
                                val label = if (factor == 0.5) "0.5x" else "${factor.toInt()}x"
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (selected) palette.accent else palette.card)
                                        .border(
                                            1.dp,
                                            if (selected) palette.accent else palette.hairline,
                                            RoundedCornerShape(18.dp)
                                        )
                                        .clickable { onScaleChange(factor) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = AltisMonoFigure,
                                        color = if (selected) palette.onAccent else palette.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                if (timers.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Active timers",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.inkPrimary
                                )
                                timers.values.forEachIndexed { idx, timer ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = timer.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.inkSecondary
                                            )
                                            Text(
                                                text = if (timer.finished) {
                                                    "Done"
                                                } else {
                                                    StepTimerParser.formatClock(timer.remainingSeconds)
                                                },
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (timer.finished) palette.accent else palette.inkPrimary
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TimerControlChip(
                                                label = when {
                                                    timer.finished -> "Restart"
                                                    timer.running -> "Pause"
                                                    else -> "Resume"
                                                },
                                                highlighted = timer.finished || !timer.running,
                                                onClick = {
                                                    timers = if (timer.finished) {
                                                        timers + (
                                                            timer.id to timer.copy(
                                                                remainingSeconds = timer.totalSeconds,
                                                                running = true,
                                                                finished = false
                                                            )
                                                        )
                                                    } else {
                                                        timers + (timer.id to timer.copy(running = !timer.running))
                                                    }
                                                }
                                            )
                                            TimerControlChip(
                                                label = "Dismiss",
                                                highlighted = false,
                                                onClick = { timers = timers - timer.id }
                                            )
                                        }
                                    }
                                    if (idx < timers.size - 1) {
                                        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ingredients",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.inkPrimary
                                )
                                Text(
                                    text = "${checkedIngredients.size}/${recipe.ingredients.size}",
                                    style = AltisMonoFigure,
                                    color = palette.inkMuted
                                )
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                recipe.ingredients.forEachIndexed { idx, item ->
                                    val checked = idx in checkedIngredients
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
                                            .padding(vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.formattedQuantity(scale),
                                            style = AltisMonoFigure.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (checked) palette.inkMuted else palette.inkPrimary,
                                            modifier = Modifier.width(80.dp)
                                        )
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (checked) palette.inkMuted else palette.inkPrimary,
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
                                                    size = 12.dp
                                                )
                                            }
                                        }
                                    }
                                    if (idx < recipe.ingredients.lastIndex) {
                                        HorizontalDivider(thickness = 1.dp, color = palette.hairline.copy(alpha = 0.55f))
                                    }
                                }
                            }
                        }
                    }
                }

                if (recipe.steps.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Directions",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.inkPrimary
                                    )
                                    Text(
                                        text = "${completedSteps.size}/${recipe.steps.size}",
                                        style = AltisMonoFigure,
                                        color = palette.inkMuted
                                    )
                                }

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    recipe.steps.forEachIndexed { index, step ->
                                        val done = index in completedSteps
                                        val durations = remember(step) { StepTimerParser.extractDurations(step) }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    completedSteps = if (done) {
                                                        completedSteps - index
                                                    } else {
                                                        completedSteps + index
                                                    }
                                                }
                                                .padding(vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (done) palette.inkMuted else palette.accent
                                            )
                                            Text(
                                                text = step,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                                                ),
                                                color = if (done) palette.inkMuted else palette.inkPrimary
                                            )

                                            if (durations.isNotEmpty()) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    durations.forEachIndexed { dIndex, duration ->
                                                        val timerId = "${index}_$dIndex"
                                                        val active = timers[timerId]
                                                        val chipLabel = when {
                                                            active == null -> "Timer ${duration.label}"
                                                            active.finished -> "Done"
                                                            active.running -> StepTimerParser.formatClock(active.remainingSeconds)
                                                            else -> "Paused ${StepTimerParser.formatClock(active.remainingSeconds)}"
                                                        }
                                                        TimerControlChip(
                                                            label = chipLabel,
                                                            highlighted = active != null && (active.running || active.finished),
                                                            onClick = {
                                                                startOrToggleTimer(
                                                                    id = timerId,
                                                                    stepNumber = index + 1,
                                                                    label = duration.label,
                                                                    seconds = duration.seconds
                                                                )
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (index < recipe.steps.lastIndex) {
                                            HorizontalDivider(thickness = 1.dp, color = palette.hairline.copy(alpha = 0.55f))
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

@Composable
private fun TimerControlChip(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAltisPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlighted) palette.accent else palette.raised)
            .border(
                width = 1.dp,
                color = if (highlighted) palette.accent else palette.hairline,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = AltisMonoFigure,
            color = if (highlighted) palette.onAccent else palette.inkPrimary
        )
    }
}

private fun playTimerChime() {
    runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 450)
    }
}