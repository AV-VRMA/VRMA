package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.AircraftLookupService
import com.example.data.AirlineDirectory
import com.example.ui.theme.MonoFontFamily
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

object AirlineImageLoaderProvider {
    @Volatile
    private var loader: ImageLoader? = null

    // Cache the winning CDN tier per IATA code so LazyColumn scrolling never re-triggers failed tiers
    internal val resolvedTierCache = ConcurrentHashMap<String, Int>()

    fun get(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: run {
                val appContext = context.applicationContext
                val imageClient = OkHttpClient.Builder()
                    .connectTimeout(12, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .removeHeader("Referer")
                            .header("User-Agent", AircraftLookupService.BROWSER_USER_AGENT)
                            .header("Accept", "image/avif,image/webp,image/png,image/svg+xml,image/*;q=0.8,*/*;q=0.5")
                            .build()
                        val response = chain.proceed(req)

                        // Automatically reject Google Flights' generic grey tailfin placeholder PNG
                        // (HTTP 200 OK) so Coil seamlessly cascades to MakeMyTrip -> Wego.
                        val isGstaticLogo = req.url.host.equals("www.gstatic.com", ignoreCase = true) &&
                            req.url.encodedPath.contains("/flights/airline_logos/")
                        if (isGstaticLogo && response.isSuccessful) {
                            val bytes = try {
                                response.peekBody(32_768).bytes()
                            } catch (_: Exception) {
                                ByteArray(0)
                            }
                            if (isGoogleGenericGreyTailfin(bytes)) {
                                response.close()
                                return@addInterceptor Response.Builder()
                                    .request(req)
                                    .protocol(Protocol.HTTP_1_1)
                                    .code(404)
                                    .message("Generic Google Flights tailfin placeholder rejected")
                                    .body(ByteArray(0).toResponseBody("text/plain".toMediaType()))
                                    .build()
                            }
                        }
                        response
                    }
                    .build()

                // Dedicated v2 disk cache directory ensures any previously cached Google grey
                // tailfin placeholders from earlier app installs are bypassed immediately.
                val diskCache = DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "aero_image_cache_v2"))
                    .maxSizePercent(0.03)
                    .build()

                ImageLoader.Builder(appContext)
                    .okHttpClient(imageClient)
                    .diskCache(diskCache)
                    .components {
                        add(SvgDecoder.Factory())
                    }
                    .crossfade(160)
                    .build()
            }.also { loader = it }
        }
    }

    /**
     * Detects Google Flights' generic grey airplane tailfin placeholder via:
     * 1. Exact SHA-256 match against the known gstatic placeholder PNG (`PO.png`), AND
     * 2. Resilient pixel-level check for a purely achromatic mid-grey silhouette (zero color
     *    saturation and zero dark brand ink), catching any re-encoded variant Google may serve.
     */
    internal fun isGoogleGenericGreyTailfin(bytes: ByteArray): Boolean {
        if (AirlineDirectory.isGoogleGenericTailfinBytes(bytes)) return true
        val bitmap = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        } ?: return false

        return try {
            isMonochromeMidGreySilhouette(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun isMonochromeMidGreySilhouette(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return false

        var sampled = 0
        var visible = 0
        var neutralMidGrey = 0
        var hasDarkInk = false
        var hasBrandColor = false

        val stepX = (w / 35).coerceAtLeast(1)
        val stepY = (h / 35).coerceAtLeast(1)

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                sampled++
                val a = (px ushr 24) and 0xFF
                if (a >= 40) {
                    visible++
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    val chroma = max(abs(r - g), max(abs(g - b), abs(r - b)))
                    val luma = (r * 299 + g * 587 + b * 114) / 1000
                    if (chroma > 12) {
                        hasBrandColor = true
                    }
                    if (luma < 85 && a >= 180) {
                        hasDarkInk = true
                    }
                    if (chroma <= 10 && luma in 100..225) {
                        neutralMidGrey++
                    }
                }
                x += stepX
            }
            y += stepY
        }

        if (sampled == 0 || visible == 0) return true
        val coverage = visible.toFloat() / sampled.toFloat()
        val greyRatio = neutralMidGrey.toFloat() / visible.toFloat()
        return !hasBrandColor && !hasDarkInk && greyRatio >= 0.96f && coverage in 0.06f..0.72f
    }
}

/**
 * High-performance 44x44dp rounded-square (10dp corner radius) airline logo component
 * with automatic 4-tier CDN cascade, Google grey tailfin placeholder rejection, and tier caching:
 * 1. Google Flights CDN: https://www.gstatic.com/flights/airline_logos/70px/{IATA}.png (rejects generic grey tailfin)
 * 2. MakeMyTrip Backup: https://imgak.mmtcdn.com/flights/assets/media/dt/common/icons/{IATA}.png?v=19
 * 3. Wego Backup: https://assets.wego.com/image/upload/h_240,c_fill,f_png,q_auto:best,g_auto/v20240602/flights/airlines_square/{IATA}.png
 * 4. Duffel Vector SVG: https://assets.duffel.com/img/airlines/for-light-background/full-color-logo/{IATA}.svg
 * 5. Offline Final Fallback: Styled 44x44dp rounded-square badge showing uppercase 2-letter IATA code.
 */
@Composable
fun AirlineLogoBadge(
    airlineCode: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 10.dp
) {
    val context = LocalContext.current
    val normalizedCode = remember(airlineCode) {
        AirlineDirectory.normalizedCode(airlineCode).take(2).ifEmpty { "FL" }
    }
    val cascadeUrls = remember(normalizedCode) {
        AirlineDirectory.getLogoCascadeUrls(normalizedCode)
    }
    val accentColor = remember(normalizedCode) {
        AirlineDirectory.getAccentColor(normalizedCode)
    }
    val airlineName = remember(normalizedCode) {
        AirlineDirectory.getAirlineName(normalizedCode)
    }

    var tierIndex by remember(normalizedCode) {
        mutableIntStateOf(AirlineImageLoaderProvider.resolvedTierCache[normalizedCode] ?: 0)
    }
    var isLoaded by remember(normalizedCode, tierIndex) { mutableStateOf(false) }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val imageLoader = remember(context) { AirlineImageLoaderProvider.get(context) }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (tierIndex >= cascadeUrls.size) {
            RoundedSquareIataFallbackBadge(
                code = normalizedCode,
                accentColor = accentColor,
                size = size,
                cornerRadius = cornerRadius
            )
        } else {
            val currentUrl = cascadeUrls[tierIndex]
            val request = remember(currentUrl, context) {
                ImageRequest.Builder(context)
                    .data(currentUrl)
                    .size(140)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
            }

            // Crisp frosted bright white container (rgba(255, 255, 255, 0.94), 6dp padding)
            // so transparent dark airline logos (AI, 6E, SQ, etc.) always pop with high contrast.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Color(0xF0FFFFFF))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFAFFFFFF),
                                accentColor.copy(alpha = 0.24f)
                            )
                        ),
                        shape = shape
                    )
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!isLoaded) {
                    Text(
                        text = normalizedCode,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.30f).sp,
                        letterSpacing = 0.4.sp,
                        color = accentColor.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }

                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = "$airlineName logo",
                    contentScale = ContentScale.Fit,
                    onSuccess = {
                        AirlineImageLoaderProvider.resolvedTierCache[normalizedCode] = tierIndex
                        isLoaded = true
                    },
                    onError = {
                        isLoaded = false
                        val nextTier = tierIndex + 1
                        tierIndex = nextTier
                        if (nextTier < cascadeUrls.size) {
                            AirlineImageLoaderProvider.resolvedTierCache[normalizedCode] = nextTier
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun RoundedSquareIataFallbackBadge(
    code: String,
    accentColor: Color,
    size: Dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor,
                        accentColor.copy(alpha = 0.78f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = code,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.34f).sp,
            letterSpacing = 0.6.sp,
            color = Color.White,
            maxLines = 1
        )
    }
}
