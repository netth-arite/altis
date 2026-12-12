package com.altis.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max

enum class AltisIconType {
    Search,
    Back,
    Share,
    MoreDots,
    Plus,
    Minus,
    Home,
    Settings,
    Cook,
    Edit,
    Delete,
    Backup,
    Check,
    Sparkle,
    Close,
    ChevronRight,
    Photo
}

@Composable
fun AltisIcon(
    type: AltisIconType,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    strokeWidth: Dp = 1.9.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (type) {
            AltisIconType.Search -> {
                val r = w * 0.31f
                val cx = w * 0.44f
                val cy = h * 0.44f
                drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)
                drawLine(
                    color = tint,
                    start = Offset(cx + r * 0.72f, cy + r * 0.72f),
                    end = Offset(w * 0.86f, h * 0.86f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }

            AltisIconType.Back -> {
                val p = Path().apply {
                    moveTo(w * 0.64f, h * 0.20f)
                    lineTo(w * 0.34f, h * 0.50f)
                    lineTo(w * 0.64f, h * 0.80f)
                }
                drawPath(p, color = tint, style = stroke)
            }

            AltisIconType.ChevronRight -> {
                val p = Path().apply {
                    moveTo(w * 0.36f, h * 0.22f)
                    lineTo(w * 0.66f, h * 0.50f)
                    lineTo(w * 0.36f, h * 0.78f)
                }
                drawPath(p, color = tint, style = stroke)
            }

            AltisIconType.Share -> {
                val arrow = Path().apply {
                    moveTo(w * 0.50f, h * 0.58f)
                    lineTo(w * 0.50f, h * 0.16f)
                    moveTo(w * 0.32f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.68f, h * 0.34f)
                }
                val tray = Path().apply {
                    moveTo(w * 0.22f, h * 0.50f)
                    lineTo(w * 0.22f, h * 0.80f)
                    lineTo(w * 0.78f, h * 0.80f)
                    lineTo(w * 0.78f, h * 0.50f)
                }
                drawPath(arrow, color = tint, style = stroke)
                drawPath(tray, color = tint, style = stroke)
            }

            AltisIconType.MoreDots -> {
                val r = w * 0.075f
                drawCircle(tint, r, Offset(w * 0.22f, h * 0.50f))
                drawCircle(tint, r, Offset(w * 0.50f, h * 0.50f))
                drawCircle(tint, r, Offset(w * 0.78f, h * 0.50f))
            }

            AltisIconType.Plus -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), sw, StrokeCap.Round)
            }

            AltisIconType.Minus -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), sw, StrokeCap.Round)
            }

            AltisIconType.Home -> {
                val roof = Path().apply {
                    moveTo(w * 0.16f, h * 0.46f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.46f)
                }
                val body = Path().apply {
                    moveTo(w * 0.24f, h * 0.42f)
                    lineTo(w * 0.24f, h * 0.84f)
                    lineTo(w * 0.76f, h * 0.84f)
                    lineTo(w * 0.76f, h * 0.42f)
                }
                val door = Path().apply {
                    moveTo(w * 0.42f, h * 0.84f)
                    lineTo(w * 0.42f, h * 0.58f)
                    lineTo(w * 0.58f, h * 0.58f)
                    lineTo(w * 0.58f, h * 0.84f)
                }
                drawPath(roof, color = tint, style = stroke)
                drawPath(body, color = tint, style = stroke)
                drawPath(door, color = tint, style = stroke)
            }

            AltisIconType.Settings -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.72f), Offset(w * 0.84f, h * 0.72f), sw, StrokeCap.Round)
                drawCircle(tint, w * 0.085f, Offset(w * 0.36f, h * 0.28f))
                drawCircle(tint, w * 0.085f, Offset(w * 0.66f, h * 0.50f))
                drawCircle(tint, w * 0.085f, Offset(w * 0.42f, h * 0.72f))
            }

            AltisIconType.Cook -> {
                val r = w * 0.33f
                drawCircle(color = tint, radius = r, center = Offset(w * 0.50f, h * 0.56f), style = stroke)
                drawLine(tint, Offset(w * 0.38f, h * 0.15f), Offset(w * 0.62f, h * 0.15f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.50f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.64f, h * 0.62f), sw, StrokeCap.Round)
            }

            AltisIconType.Edit -> {
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.80f)
                    lineTo(w * 0.26f, h * 0.58f)
                    lineTo(w * 0.68f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.32f)
                    lineTo(w * 0.42f, h * 0.74f)
                    close()
                }
                drawPath(p, color = tint, style = stroke)
            }

            AltisIconType.Delete -> {
                drawCircle(color = tint, radius = w * 0.36f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
                drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.66f, h * 0.50f), sw, StrokeCap.Round)
            }

            AltisIconType.Backup -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.22f, h * 0.16f),
                    size = Size(w * 0.56f, h * 0.68f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    style = stroke
                )
                val arrow = Path().apply {
                    moveTo(w * 0.50f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.64f)
                    moveTo(w * 0.38f, h * 0.53f)
                    lineTo(w * 0.50f, h * 0.65f)
                    lineTo(w * 0.62f, h * 0.53f)
                }
                drawPath(arrow, color = tint, style = stroke)
            }

            AltisIconType.Check -> {
                val p = Path().apply {
                    moveTo(w * 0.22f, h * 0.52f)
                    lineTo(w * 0.42f, h * 0.72f)
                    lineTo(w * 0.80f, h * 0.30f)
                }
                drawPath(p, color = tint, style = stroke)
            }

            AltisIconType.Sparkle -> {
                val star = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.58f, h * 0.42f)
                    lineTo(w * 0.86f, h * 0.50f)
                    lineTo(w * 0.58f, h * 0.58f)
                    lineTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.42f, h * 0.58f)
                    lineTo(w * 0.14f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.42f)
                    close()
                }
                drawPath(star, color = tint, style = stroke)
            }

            AltisIconType.Close -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), sw, StrokeCap.Round)
            }

            AltisIconType.Photo -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = stroke
                )
                drawCircle(tint, w * 0.065f, Offset(w * 0.34f, h * 0.39f))
                val hills = Path().apply {
                    moveTo(w * 0.18f, h * 0.72f)
                    lineTo(w * 0.42f, h * 0.52f)
                    lineTo(w * 0.58f, h * 0.66f)
                    lineTo(w * 0.70f, h * 0.56f)
                    lineTo(w * 0.84f, h * 0.72f)
                }
                drawPath(hills, color = tint, style = stroke)
            }
        }
    }
}

object RecipePhotoStorage {
    suspend fun savePickedPhoto(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val decoded: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val largest = max(info.size.width, info.size.height).coerceAtLeast(1)
                        if (largest > 1200) {
                            val scale = 1200f / largest.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * scale).toInt().coerceAtLeast(1),
                                (info.size.height * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                        ?: error("Could not read selected image.")
                    val rotationDegrees = runCatching {
                        bytes.inputStream().use { stream ->
                            when (ExifInterface(stream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )) {
                                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                        }
                    }.getOrDefault(0f)

                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val largest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (largest / sample > 1200) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        ?: error("Could not decode selected image.")

                    if (rotationDegrees != 0f) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees) }
                        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                            if (it != raw) raw.recycle()
                        }
                    } else {
                        raw
                    }
                }

                val dir = File(context.filesDir, "recipe_photos").apply { mkdirs() }
                val outFile = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { out ->
                    val saved = decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    if (!saved) error("Could not save compressed photo.")
                }
                decoded.recycle()

                "file://${outFile.absolutePath}"
            }
        }
}

private object RecipeImageLoader {
    private val cache = LruCache<String, ImageBitmap>(40)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun load(context: Context, source: String): ImageBitmap? {
        cache.get(source)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bmp = when {
                    source.startsWith("file://") || source.startsWith("/") -> {
                        val path = source.removePrefix("file://")
                        val file = File(path)
                        if (!file.exists()) return@runCatching null
                        decodeFileSampled(file.absolutePath)
                    }

                    source.startsWith("content://") -> {
                        val uri = Uri.parse(source)
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: return@runCatching null
                        decodeBytesSampled(bytes)
                    }

                    else -> {
                        val request = Request.Builder()
                            .url(source)
                            .header(
                                "User-Agent",
                                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile"
                            )
                            .build()
                        val bytes = client.newCall(request).execute().use { resp ->
                            if (!resp.isSuccessful) return@runCatching null
                            resp.body?.bytes()
                        } ?: return@runCatching null
                        decodeBytesSampled(bytes)
                    }
                }?.asImageBitmap() ?: return@runCatching null

                cache.put(source, bmp)
                bmp
            }.getOrNull()
        }
    }

    private fun decodeBytesSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val largest = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (largest / sample > 720) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun decodeFileSampled(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val largest = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (largest / sample > 720) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, opts)
    }
}

@Composable
fun RemoteRecipeImage(
    imageUrl: String?,
    title: String,
    subtitleBadge: String?,
    modifier: Modifier = Modifier
) {
    val palette = LocalAltisPalette.current
    val context = LocalContext.current
    var bitmap by remember(imageUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(imageUrl) {
        bitmap = if (!imageUrl.isNullOrBlank()) {
            RecipeImageLoader.load(context, imageUrl)
        } else {
            null
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        val initials = remember(title) {
            title.split(Regex("""\s+"""))
                .filter { it.isNotBlank() }
                .take(2)
                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                .joinToString("")
                .ifBlank { "A" }
        }
        Box(
            modifier = modifier.background(palette.raised),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.34f
                drawCircle(
                    color = palette.accent.copy(alpha = 0.08f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = palette.accent.copy(alpha = 0.05f),
                    radius = r * 1.28f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(palette.card.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent
                    )
                }
                if (!subtitleBadge.isNullOrBlank()) {
                    Text(
                        text = subtitleBadge,
                        style = AltisMonoFigure,
                        color = palette.inkSecondary
                    )
                }
            }
        }
    }
}