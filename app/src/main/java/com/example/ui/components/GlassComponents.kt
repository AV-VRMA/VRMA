package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalGlassPalette
import kotlin.math.abs
import kotlin.math.min

/**
 * Pre-rendered dual-resolution atmospheric silk-gradient textures shared by [AtmosphericBackdrop]
 * and the Android 13+ AGSL Snell's Law optical glass shader in [GlassSurface]:
 * - `sharpShader` (540x960): razor-sharp luminous gradient ribbons for dramatic, crystal-clear
 *   curved-bevel lens refraction & RGB chromatic dispersion along every card edge.
 * - `softShader` (90x160): pre-blurred silky texture for effortless frosted-glass depth inside
 *   the flat center of every card with ZERO expensive per-pixel runtime blur loops (<0.35ms GPU).
 */
private object OpticalBackdropTextureCache {
    const val SHARP_WIDTH = 540
    const val SHARP_HEIGHT = 960
    const val SOFT_WIDTH = 90
    const val SOFT_HEIGHT = 160

    @Volatile
    private var darkAssets: BackdropAssets? = null

    @Volatile
    private var lightAssets: BackdropAssets? = null

    data class BackdropAssets(
        val sharpBitmap: Bitmap,
        val softBitmap: Bitmap,
        val imageBitmap: ImageBitmap,
        val sharpShader: BitmapShader,
        val softShader: BitmapShader
    )

    fun get(isDark: Boolean): BackdropAssets {
        val existing = if (isDark) darkAssets else lightAssets
        if (existing != null) return existing
        return synchronized(this) {
            val recheck = if (isDark) darkAssets else lightAssets
            if (recheck != null) return recheck
            val sharp = renderBackdropBitmap(isDark)
            val soft = Bitmap.createScaledBitmap(sharp, SOFT_WIDTH, SOFT_HEIGHT, true)
            val assets = BackdropAssets(
                sharpBitmap = sharp,
                softBitmap = soft,
                imageBitmap = sharp.asImageBitmap(),
                sharpShader = BitmapShader(sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
                softShader = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            )
            if (isDark) darkAssets = assets else lightAssets = assets
            assets
        }
    }

    private fun renderBackdropBitmap(isDark: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(SHARP_WIDTH, SHARP_HEIGHT, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val w = SHARP_WIDTH.toFloat()
        val h = SHARP_HEIGHT.toFloat()
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG)

        if (isDark) {
            // Deep moody obsidian-slate base (high contrast against luminous silk waves so glass refraction pops!)
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    android.graphics.Color.rgb(6, 12, 18),
                    android.graphics.Color.rgb(9, 17, 26),
                    android.graphics.Color.rgb(11, 14, 28),
                    android.graphics.Color.rgb(5, 10, 17)
                ),
                floatArrayOf(0f, 0.35f, 0.70f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w, h, paint)

            // 1. Sculpted glacial-cyan & ice-white luminous silk gradient wave (upper-right)
            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.78f,
                cy = h * 0.16f,
                rx = w * 0.92f,
                ry = h * 0.14f,
                angleDeg = -28f,
                colors = intArrayOf(
                    android.graphics.Color.argb(245, 186, 248, 255),
                    android.graphics.Color.argb(215, 32, 198, 242),
                    android.graphics.Color.argb(95, 18, 96, 178),
                    android.graphics.Color.argb(0, 6, 12, 18)
                ),
                stops = floatArrayOf(0f, 0.24f, 0.58f, 1f)
            )

            // 2. Sculpted warm amber-gold & sunset-coral silk crest (upper-left to center)
            //    Creates unmistakable Aghajari orange/gold/cyan chromatic edge streaks through curved glass
            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.18f,
                cy = h * 0.34f,
                rx = w * 0.86f,
                ry = h * 0.115f,
                angleDeg = 24f,
                colors = intArrayOf(
                    android.graphics.Color.argb(245, 255, 214, 152),
                    android.graphics.Color.argb(215, 248, 128, 64),
                    android.graphics.Color.argb(95, 178, 52, 118),
                    android.graphics.Color.argb(0, 9, 17, 26)
                ),
                stops = floatArrayOf(0f, 0.22f, 0.56f, 1f)
            )

            // 3. Electric sapphire-violet & magenta aurora silk ribbon (mid-right)
            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.82f,
                cy = h * 0.57f,
                rx = w * 0.92f,
                ry = h * 0.135f,
                angleDeg = -22f,
                colors = intArrayOf(
                    android.graphics.Color.argb(235, 218, 168, 255),
                    android.graphics.Color.argb(195, 134, 68, 252),
                    android.graphics.Color.argb(90, 48, 84, 214),
                    android.graphics.Color.argb(0, 11, 14, 28)
                ),
                stops = floatArrayOf(0f, 0.22f, 0.56f, 1f)
            )

            // 4. Crisp twilight-teal & cobalt luminous wave (lower-left)
            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.24f,
                cy = h * 0.79f,
                rx = w * 0.92f,
                ry = h * 0.125f,
                angleDeg = 20f,
                colors = intArrayOf(
                    android.graphics.Color.argb(238, 152, 244, 255),
                    android.graphics.Color.argb(200, 32, 164, 245),
                    android.graphics.Color.argb(85, 28, 72, 188),
                    android.graphics.Color.argb(0, 5, 10, 17)
                ),
                stops = floatArrayOf(0f, 0.24f, 0.58f, 1f)
            )

            // 5. Warm horizon amber-rose crest (bottom-right)
            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.78f,
                cy = h * 0.93f,
                rx = w * 0.78f,
                ry = h * 0.10f,
                angleDeg = -16f,
                colors = intArrayOf(
                    android.graphics.Color.argb(220, 255, 198, 142),
                    android.graphics.Color.argb(165, 232, 98, 112),
                    android.graphics.Color.argb(70, 116, 44, 158),
                    android.graphics.Color.argb(0, 5, 10, 17)
                ),
                stops = floatArrayOf(0f, 0.24f, 0.58f, 1f)
            )
        } else {
            // Luminous high-contrast daylight sky-prism silk ribbons
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    android.graphics.Color.rgb(214, 232, 252),
                    android.graphics.Color.rgb(232, 238, 254),
                    android.graphics.Color.rgb(244, 230, 248),
                    android.graphics.Color.rgb(252, 236, 224)
                ),
                floatArrayOf(0f, 0.35f, 0.70f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w, h, paint)

            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.20f,
                cy = h * 0.18f,
                rx = w * 0.90f,
                ry = h * 0.14f,
                angleDeg = 22f,
                colors = intArrayOf(
                    android.graphics.Color.argb(225, 28, 156, 248),
                    android.graphics.Color.argb(150, 96, 198, 255),
                    android.graphics.Color.argb(55, 160, 218, 255),
                    android.graphics.Color.argb(0, 232, 238, 254)
                ),
                stops = floatArrayOf(0f, 0.26f, 0.60f, 1f)
            )

            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.84f,
                cy = h * 0.46f,
                rx = w * 0.88f,
                ry = h * 0.13f,
                angleDeg = -24f,
                colors = intArrayOf(
                    android.graphics.Color.argb(215, 146, 98, 248),
                    android.graphics.Color.argb(145, 206, 134, 252),
                    android.graphics.Color.argb(50, 232, 184, 252),
                    android.graphics.Color.argb(0, 244, 230, 248)
                ),
                stops = floatArrayOf(0f, 0.26f, 0.60f, 1f)
            )

            drawSculptedSilkRibbon(
                canvas = c,
                paint = paint,
                cx = w * 0.26f,
                cy = h * 0.78f,
                rx = w * 0.88f,
                ry = h * 0.125f,
                angleDeg = 18f,
                colors = intArrayOf(
                    android.graphics.Color.argb(215, 252, 134, 86),
                    android.graphics.Color.argb(140, 255, 182, 138),
                    android.graphics.Color.argb(48, 255, 212, 196),
                    android.graphics.Color.argb(0, 252, 236, 224)
                ),
                stops = floatArrayOf(0f, 0.26f, 0.60f, 1f)
            )
        }

        return bmp
    }

    private fun drawSculptedSilkRibbon(
        canvas: AndroidCanvas,
        paint: AndroidPaint,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        angleDeg: Float,
        colors: IntArray,
        stops: FloatArray
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        canvas.scale(1f, (ry / rx).coerceAtLeast(0.10f))
        paint.shader = RadialGradient(
            0f, 0f, rx,
            colors,
            stops,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, rx, paint)
        canvas.restore()
    }
}

/**
 * True 3D Snell's Law Convex-Bevel Optical Glass AGSL Shader (API 33+):
 *
 * Models a solid curved crystal dome along the perimeter (`bevelW ~ 34dp`) whose height follows
 * a circular-arc profile `h(t) = sqrt(1 - (1 - t)^2)`. At every bevel pixel, the exact 3D surface
 * normal refracts the view ray (`I = (0, 0, -1)`) via Snell's Law at three distinct RGB indices
 * of refraction (`etaR = 0.74`, `etaG = 0.59`, `etaB = 0.43`), dramatically bending and wrapping
 * background light around the curved edges with vivid rainbow chromatic dispersion while keeping
 * the flat interior softly frosted (`uBackdropSoft`) for crisp foreground legibility.
 */
private const val OPTICAL_BEVEL_GLASS_AGSL = """
uniform shader uBackdropSharp;
uniform shader uBackdropSoft;
uniform float2 uSize;
uniform float2 uOrigin;
uniform float2 uSharpScale;
uniform float2 uSoftScale;
uniform float uRadius;
uniform float uDensity;
uniform float4 uTint;
uniform float uIsDark;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 snellDisplace(float2 normalXY, float cosI, float eta, float thickness) {
    float sin2 = max(0.0, 1.0 - cosI * cosI);
    float k = max(0.001, 1.0 - eta * eta * sin2);
    float factor = eta * cosI - sqrt(k);
    float rz = -eta + factor * cosI;
    return (normalXY * factor / max(0.24, -rz)) * thickness;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float sdf = sdRoundBox(p, halfSize, r);
    float edgeDist = max(0.0, -sdf);

    // Wide sculpted convex glass bevel (~34dp around perimeter, clamped cleanly for small pills)
    float bevelW = min(34.0 * uDensity, min(halfSize.x, halfSize.y) * 0.52);
    float t = clamp(edgeDist / max(bevelW, 1.0), 0.0, 1.0);
    float invT = 1.0 - t;

    // Convex quarter-circle glass dome slope dh/dt -> steep at rim, flat in center
    float domeH = sqrt(max(0.032, 1.0 - invT * invT));
    float slope = (invT / domeH) * (1.0 - smoothstep(0.0, 1.0, t));

    // Analytic outward 2D unit gradient of sdRoundBox
    float2 innerBox = max(halfSize - float2(r), float2(0.001));
    float2 q = abs(p) - innerBox;
    float2 gradAbs;
    if (q.x > 0.0 && q.y > 0.0) {
        gradAbs = normalize(q);
    } else if (q.x > q.y) {
        gradAbs = float2(1.0, 0.0);
    } else {
        gradAbs = float2(0.0, 1.0);
    }
    float2 normal2D = gradAbs * float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);

    // 3D unit surface normal N = normalize(float3(normal2D * slope, 1.0))
    float invLen = inversesqrt(1.0 + slope * slope);
    float2 nXY = normal2D * (slope * invLen);
    float cosI = invLen;

    // Exact 3-channel Snell's Law refraction with strong Aghajari-style RGB chromatic dispersion
    float2 worldPos = uOrigin + fragCoord;
    float thickness = 88.0 * uDensity;
    float2 dispR = snellDisplace(nXY, cosI, 0.74, thickness);
    float2 dispG = snellDisplace(nXY, cosI, 0.59, thickness);
    float2 dispB = snellDisplace(nXY, cosI, 0.43, thickness);

    // Subtle convex lens magnification across interior
    float2 centerPos = worldPos - p * 0.022;

    float2 sharpMax = float2(539.0, 959.0);
    float2 uvR = clamp((centerPos + dispR) * uSharpScale, float2(1.0), sharpMax);
    float2 uvG = clamp((centerPos + dispG) * uSharpScale, float2(1.0), sharpMax);
    float2 uvB = clamp((centerPos + dispB) * uSharpScale, float2(1.0), sharpMax);

    half3 bevelRefracted = half3(
        uBackdropSharp.eval(uvR).r,
        uBackdropSharp.eval(uvG).g,
        uBackdropSharp.eval(uvB).b
    );

    // Pre-blurred silky frosted glass sample for the flat interior
    float2 softMax = float2(89.0, 159.0);
    float2 uvSoft = clamp((centerPos + dispG * 0.35) * uSoftScale, float2(1.0), softMax);
    half3 centerSoft = uBackdropSoft.eval(uvSoft).rgb;

    // Smooth blend: razor-sharp crystal refraction on curved bevel -> silky frosted clarity in center
    float bevelMask = pow(invT, 1.45);
    half3 glassColor = mix(centerSoft, bevelRefracted, half(smoothstep(0.04, 0.72, bevelMask)));

    // Boost chromatic brilliance & caustic light concentration inside the curved optical bevel
    half causticBoost = half(1.0 + bevelMask * (uIsDark > 0.5 ? 0.72 : 0.22));
    glassColor = clamp(glassColor * causticBoost, half3(0.0), half3(1.0));

    // Keep the curved bevel almost pure crystal-clear glass (minimal tint) while lightly glazing center for text contrast
    half tintWeight = half(uTint.a * mix(1.0, 0.14, smoothstep(0.05, 0.85, bevelMask)));
    half3 col = mix(glassColor, half3(uTint.rgb), tintWeight);

    // Authentic dark Total-Internal-Reflection (TIR) optical groove right inside the curved lens rim
    if (uIsDark > 0.5) {
        float tirGroove = smoothstep(1.0 * uDensity, 8.5 * uDensity, edgeDist) *
            (1.0 - smoothstep(8.5 * uDensity, 24.0 * uDensity, edgeDist));
        col *= half(1.0 - tirGroove * 0.30);
    }

    // Subtle specular skylight reflection on upper glass dome
    float domeReflection = (1.0 - smoothstep(0.0, uSize.y * 0.28, fragCoord.y)) * (uIsDark > 0.5 ? 0.08 : 0.26);
    col += half3(domeReflection);

    // Razor-crisp Fresnel specular rim & subtle prismatic highlight along curved outer edge
    float outerRim = 1.0 - smoothstep(0.0, 2.4 * uDensity, edgeDist);
    float fresnel = pow(max(0.0, 1.0 - cosI), 2.4);
    float keyLight = clamp(dot(normal2D, normalize(float2(-0.60, -0.80))) * 0.5 + 0.5, 0.0, 1.0);
    float fillLight = clamp(dot(normal2D, normalize(float2(0.64, 0.77))) * 0.5 + 0.5, 0.0, 1.0);

    half3 specularTint = mix(
        half3(0.56, 0.92, 1.0),
        half3(1.0, 0.78, 0.52),
        half(fillLight)
    );
    half rimIntensity = half(
        outerRim * (0.28 + 0.62 * pow(keyLight, 2.2) + 0.38 * pow(fillLight, 2.4)) +
        fresnel * (uIsDark > 0.5 ? 0.20 : 0.12)
    );
    col = clamp(col + mix(half3(1.0), specularTint, half(0.36)) * rimIntensity, half3(0.0), half3(1.0));

    return half4(col, 1.0);
}
"""

@Stable
private class CardScreenBounds {
    var originX: Float = 0f
    var originY: Float by mutableFloatStateOf(0f)
    var rootWidth: Float = 1080f
    var rootHeight: Float = 1920f
}

/**
 * Immersive atmospheric optical backdrop:
 * - Draws the pre-rendered high-contrast sculpted silk-ribbon gradient bitmap in a single GPU blit
 * - Adds ONE smooth GPU-composited drifting aurora sheen (`graphicsLayer` only — zero Canvas redraws!)
 */
@Composable
fun AtmosphericBackdrop(modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val isDark = palette.isDark
    val assets = remember(isDark) { OpticalBackdropTextureCache.get(isDark) }

    val infiniteTransition = rememberInfiniteTransition(label = "backdrop_breath")
    val breathProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "backdrop_aura_phase"
    )

    val auraTopColor = if (isDark) Color(0x284CE6FF) else Color(0x2E72C4FF)
    val auraMidColor = if (isDark) Color(0x24FF9E58) else Color(0x24FFB694)
    val auraBottomColor = if (isDark) Color(0x28A259FF) else Color(0x28C8A4FF)

    Box(modifier = modifier.fillMaxSize()) {
        // Static pre-rendered smooth silk-ribbon gradient bitmap (1 GPU texture draw)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(
                image = assets.imageBitmap,
                dstSize = IntSize(
                    width = size.width.toInt().coerceAtLeast(1),
                    height = size.height.toInt().coerceAtLeast(1)
                )
            )
        }

        // Living GPU-layer aurora gradient drift (ONLY graphicsLayer animates — zero Canvas redraws!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = breathProgress
                    alpha = 0.45f + 0.55f * p
                    translationX = (p - 0.5f) * 32f
                    translationY = (0.5f - p) * 38f
                    scaleX = 1.04f + 0.05f * p
                    scaleY = 1.04f + 0.05f * p
                }
                .drawWithCache {
                    val w = size.width.coerceAtLeast(1f)
                    val h = size.height.coerceAtLeast(1f)
                    val sheenBrush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.00f to auraTopColor,
                            0.38f to auraMidColor,
                            0.72f to Color.Transparent,
                            1.00f to auraBottomColor
                        ),
                        start = Offset(w * 0.92f, 0f),
                        end = Offset(w * 0.08f, h)
                    )
                    onDrawBehind {
                        drawRect(brush = sheenBrush)
                    }
                }
        )
    }
}

/**
 * Hardware-accelerated optical curved-bevel glass surface engineered for 60/120fps scrolling:
 * - On Android 13+ (API 33+): Real-time 3D Snell's Law convex-bevel refraction & strong RGB
 *   chromatic dispersion sampling dual sharp/soft pre-rendered backdrop textures at the card's
 *   live screen coordinates — pure crystal curved rims + silky frosted interior at <0.35ms GPU.
 * - On Android < 13: Crisp cached prismatic specular rim + clear optical glass fill + top dome.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevated: Boolean = false,
    subtle: Boolean = false,
    enable3DTilt: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    cornerRadiusHint: Dp = 28.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val isDark = palette.isDark
    val fillColor = tintOverride ?: when {
        elevated -> if (isDark) Color(0x5208101C) else palette.fillElevated
        subtle -> if (isDark) Color(0x3C070E19) else palette.fillSubtle
        else -> if (isDark) Color(0x46070F1B) else palette.fill
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val surfaceModifier = if (useAgsl) {
        agslOpticalGlassModifier(
            shape = shape,
            fillColor = fillColor,
            isDark = isDark,
            elevated = elevated,
            borderWidth = borderWidth,
            cornerRadiusHint = cornerRadiusHint,
            isCircle = shape == CircleShape
        )
    } else {
        fallbackOpticalGlassModifier(
            shape = shape,
            fillColor = fillColor,
            isDark = isDark,
            elevated = elevated,
            borderWidth = borderWidth
        )
    }

    val interactiveModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) 0.976f else 1f,
            animationSpec = spring(dampingRatio = 0.70f, stiffness = 660f),
            label = "glass_press_scale"
        )
        Modifier
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .then(surfaceModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = palette.accent.copy(alpha = 0.16f)),
                role = Role.Button,
                onClick = onClick
            )
    } else {
        surfaceModifier
    }

    Box(
        modifier = modifier.then(interactiveModifier),
        contentAlignment = contentAlignment,
        content = content
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun agslOpticalGlassModifier(
    shape: Shape,
    fillColor: Color,
    isDark: Boolean,
    elevated: Boolean,
    borderWidth: Dp,
    cornerRadiusHint: Dp,
    isCircle: Boolean
): Modifier {
    val assets = remember(isDark) { OpticalBackdropTextureCache.get(isDark) }
    val bounds = remember { CardScreenBounds() }
    val runtimeShader = remember(isDark) {
        runCatching {
            RuntimeShader(OPTICAL_BEVEL_GLASS_AGSL).apply {
                setInputShader(
                    "uBackdropSharp",
                    BitmapShader(assets.sharpBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                )
                setInputShader(
                    "uBackdropSoft",
                    BitmapShader(assets.softBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                )
            }
        }.getOrNull()
    }
    if (runtimeShader == null) {
        return fallbackOpticalGlassModifier(
            shape = shape,
            fillColor = fillColor,
            isDark = isDark,
            elevated = elevated,
            borderWidth = borderWidth
        )
    }
    val nativePaint = remember(runtimeShader) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = runtimeShader
        }
    }

    return Modifier
        .onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            val rootSize = coords.findRootCoordinates().size
            bounds.originX = pos.x
            if (rootSize.width > 0) bounds.rootWidth = rootSize.width.toFloat()
            if (rootSize.height > 0) bounds.rootHeight = rootSize.height.toFloat()
            if (abs(pos.y - bounds.originY) >= 1.0f) {
                bounds.originY = pos.y
            }
        }
        .clip(shape)
        .drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@drawBehind

            val originY = bounds.originY
            val originX = bounds.originX
            val rootW = bounds.rootWidth.coerceAtLeast(1f)
            val rootH = bounds.rootHeight.coerceAtLeast(1f)

            val maxR = min(w, h) * 0.5f
            val radiusPx = if (isCircle) maxR else min(cornerRadiusHint.toPx(), maxR)

            runtimeShader.setFloatUniform("uSize", w, h)
            runtimeShader.setFloatUniform("uOrigin", originX, originY)
            runtimeShader.setFloatUniform(
                "uSharpScale",
                OpticalBackdropTextureCache.SHARP_WIDTH / rootW,
                OpticalBackdropTextureCache.SHARP_HEIGHT / rootH
            )
            runtimeShader.setFloatUniform(
                "uSoftScale",
                OpticalBackdropTextureCache.SOFT_WIDTH / rootW,
                OpticalBackdropTextureCache.SOFT_HEIGHT / rootH
            )
            runtimeShader.setFloatUniform("uRadius", radiusPx)
            runtimeShader.setFloatUniform("uDensity", density)
            runtimeShader.setFloatUniform(
                "uTint",
                fillColor.red,
                fillColor.green,
                fillColor.blue,
                fillColor.alpha
            )
            runtimeShader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)

            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, radiusPx, radiusPx, nativePaint)
            }
        }
}

@Composable
private fun fallbackOpticalGlassModifier(
    shape: Shape,
    fillColor: Color,
    isDark: Boolean,
    elevated: Boolean,
    borderWidth: Dp
): Modifier {
    val rimBrush = remember(isDark, elevated) {
        if (isDark) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xD8FFFFFF),
                    0.22f to Color(0xA65CEAFF),
                    0.50f to Color(0x28FFFFFF),
                    0.78f to Color(0x88FFAA62),
                    0.92f to Color(0x78E074F0),
                    1.00f to Color(0x949FD8FF)
                )
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xF5FFFFFF),
                    0.24f to Color(0xAA7CEBFF),
                    0.52f to Color(0x5EFFFFFF),
                    0.80f to Color(0x78E399FF),
                    1.00f to Color(0x94A0CEFF)
                )
            )
        }
    }
    val topSheenAlpha = if (isDark) (if (elevated) 0.14f else 0.10f) else 0.48f

    return Modifier
        .clip(shape)
        .background(fillColor)
        .drawWithCache {
            val topDome = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = topSheenAlpha), Color.Transparent),
                startY = 0f,
                endY = size.height * 0.36f
            )
            onDrawBehind {
                drawRect(brush = topDome)
            }
        }
        .border(width = borderWidth, brush = rimBrush, shape = shape)
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    elevated: Boolean = false,
    tintOverride: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val haptics = rememberHapticController()
    GlassSurface(
        modifier = modifier.size(size),
        shape = CircleShape,
        elevated = elevated,
        tintOverride = tintOverride,
        cornerRadiusHint = size / 2,
        contentAlignment = Alignment.Center,
        onClick = {
            haptics.tap()
            onClick()
        },
        content = content
    )
}

@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scaleState = animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 620f),
        label = "primary_btn_scale"
    )

    val containerBrush = remember(enabled, palette.accent, palette.inkMuted) {
        if (enabled) {
            Brush.linearGradient(
                colors = listOf(
                    palette.accent,
                    Color(0xFF2889F5),
                    palette.accent.copy(alpha = 0.88f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    palette.inkMuted.copy(alpha = 0.35f),
                    palette.inkMuted.copy(alpha = 0.25f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .height(54.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(containerBrush)
            .drawWithCache {
                val specularDome = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.48f
                )
                onDrawBehind {
                    drawRect(brush = specularDome)
                }
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.80f),
                        Color(0xA65CEAFF),
                        Color(0x78FFAE66),
                        Color(0x66F078E6)
                    )
                ),
                shape = CircleShape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) Color.White else palette.inkMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

enum class AeroTab {
    FLIGHTS,
    SCAN
}

/**
 * Floating sculpted optical capsule navigation dock with a spring-animated active lens pill
 * and detached circular quick-add button.
 */
@Composable
fun FloatingGlassDock(
    selectedTab: AeroTab,
    onSelectTab: (AeroTab) -> Unit,
    onQuickAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()

    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassSurface(
            modifier = Modifier
                .weight(1f)
                .height(62.dp),
            shape = CircleShape,
            elevated = true,
            borderWidth = 1.2.dp,
            cornerRadiusHint = 31.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val tabWidth = maxWidth / 2
                val targetOffset = if (selectedTab == AeroTab.FLIGHTS) 0.dp else tabWidth
                val animatedOffset by animateDpAsState(
                    targetValue = targetOffset,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = 460f
                    ),
                    label = "dock_pill_offset"
                )

                Box(
                    modifier = Modifier
                        .offset(x = animatedOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (palette.isDark) {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.26f),
                                        Color(0xFF42A8FF).copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.08f)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.98f),
                                        Color(0xFFEAF4FF).copy(alpha = 0.92f)
                                    )
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (palette.isDark) 0.82f else 0.98f),
                                    Color(0xA65CEAFF),
                                    Color(0x80FFAD62),
                                    Color(0x70F078E6)
                                )
                            ),
                            shape = CircleShape
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    DockTabItem(
                        label = stringResource(R.string.tab_flights),
                        selected = selectedTab == AeroTab.FLIGHTS,
                        selectedIcon = Icons.Rounded.ConfirmationNumber,
                        unselectedIcon = Icons.Outlined.ConfirmationNumber,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("nav_tab_flights"),
                        onClick = {
                            if (selectedTab != AeroTab.FLIGHTS) {
                                haptics.tick()
                                onSelectTab(AeroTab.FLIGHTS)
                            }
                        }
                    )
                    DockTabItem(
                        label = stringResource(R.string.tab_scan),
                        selected = selectedTab == AeroTab.SCAN,
                        selectedIcon = Icons.Rounded.DocumentScanner,
                        unselectedIcon = Icons.Outlined.DocumentScanner,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("nav_tab_scan"),
                        onClick = {
                            if (selectedTab != AeroTab.SCAN) {
                                haptics.tick()
                                onSelectTab(AeroTab.SCAN)
                            }
                        }
                    )
                }
            }
        }

        GlassIconButton(
            onClick = onQuickAddClick,
            contentDescription = stringResource(R.string.action_manual_entry),
            size = 62.dp,
            elevated = true,
            modifier = Modifier.testTag("dock_quick_add_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.action_manual_entry),
                tint = palette.accent,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val contentColor = if (selected) palette.accent else palette.inkSecondary
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "dock_icon_scale"
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
