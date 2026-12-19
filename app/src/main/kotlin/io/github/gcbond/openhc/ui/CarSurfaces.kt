package io.github.gcbond.openhc.ui

import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import io.github.gcbond.openhc.R
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun CarIcon(
    @DrawableRes icon: Int,
    color: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Icon(
        painterResource(icon), description,
        if (icon == R.drawable.ic_usb) modifier.rotate(-45f) else modifier,
        tint = color,
    )
}

@Composable
internal fun BoxScope.Wallpaper(colors: CarPalette, sample: Boolean = false) {
    if (colors.glass) {
        Image(
            painterResource(R.drawable.f7_glass), contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            alignment = if (sample) Alignment.BottomCenter else Alignment.Center,
            colorFilter = if (colors.dark) ColorFilter.tint(colors.Background, BlendMode.Multiply) else null,
        )
    }
}

/** 保留原图比例。横屏让车身落在右侧，窄而高的窗口把车身居中放到文案上方。 */
@Composable
internal fun CarScene(modifier: Modifier = Modifier, banner: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val colors = Palette
    val photo = painterResource(if (colors.dark) R.drawable.f7_night else R.drawable.f7_day)
    BoxWithConstraints(modifier.background(colors.Hero)) {
        val narrow = LocalCarLayout.current.portrait && !banner
        val stacked = narrow && maxHeight >= 575.dp
        val imageHeight = if (stacked) minOf(maxWidth * .7f, maxHeight - 350.dp) else minOf(maxWidth * .41f, maxHeight)
        val designWidth = if (banner) 670.dp else 1360.dp
        val imageWidth = if (stacked) maxWidth else maxOf(designWidth, imageHeight * 3)
            .coerceAtMost(maxWidth).coerceAtMost(imageHeight * 3.8f)
        val fade = if (imageWidth > maxWidth * .85f) .48f else .22f
        val fadeEdges = imageHeight < maxHeight
        val clear = colors.Hero.copy(alpha = 0f)
        val align = if (stacked) Alignment.TopCenter else Alignment.CenterEnd
        Box(Modifier.align(align).width(imageWidth).height(imageHeight)) {
            Image(
                photo, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = if (stacked) BiasAlignment(.9f, 0f) else BiasAlignment(0f, .12f),
            )
            if (stacked) {
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(.82f to clear, 1f to colors.Hero)))
            } else {
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to colors.Hero, fade to clear)))
                if (fadeEdges) {
                    Box(Modifier.matchParentSize().background(
                        Brush.verticalGradient(0f to colors.Hero, .17f to clear, .85f to clear, 1f to colors.Hero),
                    ))
                }
                if (narrow) Box(Modifier.matchParentSize().background(colors.Hero.copy(alpha = .84f)))
            }
        }
        Box(Modifier.fillMaxSize().padding(top = if (stacked) imageHeight else 0.dp), content = content)
    }
}

/** 用同一张壁纸的低分辨率采样模拟背景虚化，兼容没有 RenderEffect 的车机。 */
internal val LocalGlass = staticCompositionLocalOf<ImageBitmap?> { null }

@Composable
internal fun rememberGlass(): ImageBitmap {
    val resources = LocalContext.current.resources
    return remember(resources) {
        val options = BitmapFactory.Options().apply { inSampleSize = 32 }
        BitmapFactory.decodeResource(resources, R.drawable.f7_glass, options).asImageBitmap()
    }
}

/** 只绘制卡片所覆盖的那一块，避免边缘的高光穿过文字。预览卡以样例自身为参照。 */
@Composable
private fun Modifier.frosted(colors: CarPalette, sample: Boolean): Modifier {
    val texture = LocalGlass.current ?: return this
    val tint = if (colors.dark) ColorFilter.tint(colors.Background, BlendMode.Multiply) else null
    var backdrop by remember { mutableStateOf(IntRect.Zero) }
    return onGloballyPositioned { card ->
        val frame = if (sample) card.parentLayoutCoordinates ?: return@onGloballyPositioned else card.findRootCoordinates()
        val offset = if (sample) card.positionInParent() else card.positionInRoot()
        val w = frame.size.width
        val h = frame.size.height
        val scale = maxOf(w.toFloat() / texture.width, h.toFloat() / texture.height)
        val width = (texture.width * scale).roundToInt()
        val height = (texture.height * scale).roundToInt()
        val x = (w - width) / 2 - offset.x.roundToInt()
        val y = (h - height) / (if (sample) 1 else 2) - offset.y.roundToInt()
        backdrop = IntRect(IntOffset(x, y), IntSize(width, height))
    }.drawBehind {
        val area = backdrop
        if (!area.isEmpty) drawImage(texture, dstOffset = area.topLeft, dstSize = area.size, colorFilter = tint)
    }
}

@Composable
internal fun Modifier.panel(
    colors: CarPalette,
    radius: Dp = colors.Radius,
    fill: Color = colors.Card,
    sample: Boolean = false,
): Modifier {
    val shape = RoundedCornerShape(radius)
    val surface = relief(colors, radius).clip(shape)
    val layer = if (colors.glass && fill == colors.Card) surface.frosted(colors, sample) else surface
    return layer.background(fill).border(1.dp, colors.CardBorder, shape)
}

/**
 * 大面积阴影用 1/3 分辨率的离屏位图缓存，只模糊阴影，不重绘内容。
 * 旧安卓硬件画布不支持 BlurMaskFilter，先在小画布上处理，避免逐帧滤镜。
 */
internal fun Modifier.relief(
    colors: CarPalette,
    radius: Dp,
    small: Boolean = false,
    inset: Boolean = false,
): Modifier {
    if (!colors.soft && (inset || !colors.glass && !small)) return this
    return drawWithCache {
        val factor = if (small || inset) 1 else 3
        val unit = 1.dp.toPx() / factor
        val margin = ceil((if (small || inset) 14 else 40) * unit).toInt()
        val width = ceil(size.width / factor).toInt() + 2 * margin
        val height = ceil(size.height / factor).toInt() + 2 * margin
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = margin.toFloat()
        val bounds = RectF(edge, edge, width - edge, height - edge)
        val blur = (if (inset) 6 else if (small) 8 else 21) * unit
        val offset = (if (inset) 3 else if (small) 4 else 11) * unit
        val corner = radius.toPx() / factor + if (inset) blur else 0f
        paint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        if (inset) {
            bounds.inset(-blur, -blur)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = blur * 2
        }
        fun layer(x: Float, y: Float, tint: Color) {
            canvas.withTranslation(x, y) {
                paint.color = tint.toArgb()
                drawRoundRect(bounds, corner, corner, paint)
            }
        }
        if (colors.soft) {
            layer(-offset, -offset, if (colors.dark) Color(0xFF313E51) else Color.White)
            layer(offset, offset, if (colors.dark) Color(0xFF101624) else Color(0xC9B8C5D9))
        } else {
            layer(0f, offset * .7f, if (colors.dark) Color(0x22000000) else Color(0x10204F9C))
        }
        val pad = factor * margin
        val dst = Rect(-pad, -pad, size.width.toInt() + pad, size.height.toInt() + pad)
        val filter = Paint(Paint.FILTER_BITMAP_FLAG)
        onDrawBehind { drawContext.canvas.nativeCanvas.drawBitmap(bitmap, null, dst, filter) }
    }
}

internal fun Modifier.track(colors: CarPalette, radius: Dp = 19.dp): Modifier =
    clip(RoundedCornerShape(radius)).background(colors.Track).relief(colors, radius, inset = true)
