package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.marketplace.MarketplaceSecurity
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val MAX_ICON_BYTES = 512 * 1024L
private const val TARGET_ICON_PX = 256

private object MarketplaceIconLoader {
    private val cache = object : LruCache<String, ImageBitmap>(64) {}
    private val failedUrls: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun getCached(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(rawUrl: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (url.isEmpty() || url.substringBefore('?').endsWith(".svg", ignoreCase = true)) {
            return@withContext null
        }
        cache.get(url)?.let { return@withContext it }
        if (url in failedUrls) return@withContext null

        val validated = runCatching {
            MarketplaceSecurity.validateRemoteUrl(url, requireHttps = true)
        }.getOrNull() ?: run {
            rememberFailure(url)
            return@withContext null
        }

        val decoded = runCatching {
            val req = Request.Builder()
                .url(validated)
                .header("Accept", "image/png,image/webp,image/jpeg,image/*;q=0.8")
                .header("User-Agent", "AirCode/1.0 (Android)")
                .get()
                .build()
            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = true).use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.contains("svg") || (contentType.isNotEmpty() && !contentType.startsWith("image/"))) {
                    return@use null
                }
                val body = resp.body ?: return@use null
                if (body.contentLength() > MAX_ICON_BYTES) return@use null

                val source = body.source()
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = source.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > MAX_ICON_BYTES) return@use null
                    out.write(chunk, 0, read)
                }
                decodeBoundedBitmap(out.toByteArray())
            }
        }.getOrNull()

        if (decoded != null) {
            cache.put(url, decoded)
        } else {
            rememberFailure(url)
        }
        decoded
    }

    private fun rememberFailure(url: String) {
        if (failedUrls.size > 160) failedUrls.clear()
        failedUrls.add(url)
    }

    private fun decodeBoundedBitmap(bytes: ByteArray): ImageBitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > TARGET_ICON_PX * 2 || bounds.outHeight / sample > TARGET_ICON_PX * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }
}

private val AvatarBgLightPalette = listOf(
    Color(0xFFEAF2FF) to Color(0xFF1D4ED8),
    Color(0xFFEDF7F1) to Color(0xFF166534),
    Color(0xFFF3EEFF) to Color(0xFF6D28D9),
    Color(0xFFFFF1E8) to Color(0xFFB45309),
    Color(0xFFEAF7F9) to Color(0xFF0E7490),
    Color(0xFFFCEEF2) to Color(0xFFBE185D)
)

private val AvatarBgDarkPalette = listOf(
    Color(0xFF1A2942) to Color(0xFF8AB4F8),
    Color(0xFF183024) to Color(0xFF7BD8A4),
    Color(0xFF282040) to Color(0xFFC4B5FD),
    Color(0xFF33261A) to Color(0xFFFCD38D),
    Color(0xFF182F36) to Color(0xFF67E8F9),
    Color(0xFF361E29) to Color(0xFFF9A8D4)
)

@Composable
internal fun MarketplaceAvatar(
    title: String,
    iconUrl: String,
    isSkill: Boolean,
    size: Dp = 44.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val cleanUrl = iconUrl.trim()
    var bitmap by remember(cleanUrl) {
        mutableStateOf(if (cleanUrl.isNotEmpty()) MarketplaceIconLoader.getCached(cleanUrl) else null)
    }

    LaunchedEffect(cleanUrl) {
        if (cleanUrl.isNotEmpty() && bitmap == null) {
            bitmap = MarketplaceIconLoader.load(cleanUrl)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val palette = if (ext.isDark) AvatarBgDarkPalette else AvatarBgLightPalette
    val seed = abs((title.lowercase(Locale.US) + if (isSkill) ":s" else ":m").hashCode())
    val (bgColor, fgColor) = palette[seed % palette.size]

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (bitmap != null) Color.White else bgColor)
            .border(0.75.dp, ext.hairlineBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "$title icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initials = remember(title) { deriveInitials(title) }
            val fontSize = when {
                size >= 64.dp -> 22.sp
                size >= 48.dp -> 17.sp
                else -> 14.sp
            }
            BasicText(
                text = initials,
                style = TextStyle(
                    color = fgColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                )
            )
        }
    }
}

private fun deriveInitials(rawTitle: String): String {
    val clean = rawTitle.trim().replace(Regex("[_./:-]+"), " ")
    val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "?"
    return if (words.size >= 2) {
        "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
    } else {
        words[0].take(2).uppercase(Locale.US)
    }
}

internal fun formatInstallCount(installs: Int): String {
    return when {
        installs >= 1_000_000 -> {
            val formatted = String.format(Locale.US, "%.1f", installs / 1_000_000.0).removeSuffix(".0")
            "${formatted}M"
        }
        installs >= 1_000 -> {
            val formatted = String.format(Locale.US, "%.1f", installs / 1_000.0).removeSuffix(".0")
            "${formatted}K"
        }
        else -> installs.toString()
    }
}

internal fun isSafeExternalLink(url: String): Boolean {
    val lower = url.trim().lowercase(Locale.US)
    return lower.startsWith("https://") || lower.startsWith("http://")
}
