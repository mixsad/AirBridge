package com.airbridge.relay.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.airbridge.relay.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 展示本地图片；animateGif 为 true 且系统是 Android 9+ 时，
 * 用系统 ImageDecoder 播放 GIF / 动态 WebP，其他情况只显示第一帧。
 */
@Composable
fun EventImageView(
    path: String,
    modifier: Modifier = Modifier,
    animateGif: Boolean = false,
    contentScale: ContentScale = ContentScale.Fit,
    decodeMaxDim: Int = 1600
) {
    val scaleType = when (contentScale) {
        ContentScale.Crop -> ImageView.ScaleType.CENTER_CROP
        ContentScale.FillBounds -> ImageView.ScaleType.FIT_XY
        else -> ImageView.ScaleType.FIT_CENTER
    }
    val canAnimate = animateGif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    if (!canAnimate) {
        val bitmap by produceState<Bitmap?>(initialValue = null, path, decodeMaxDim) {
            value = withContext(Dispatchers.IO) {
                ImageStore.decodeStaticCached(File(path), decodeMaxDim)
            }
        }
        AndroidView(
            modifier = modifier,
            factory = { context -> ImageView(context).apply { setScaleType(scaleType) } },
            update = { view ->
                view.scaleType = scaleType
                val current = view.tag as? String
                val key = "static|$path|$decodeMaxDim|${bitmap != null}"
                if (current != key) {
                    view.tag = key
                    view.setImageBitmap(bitmap)
                }
            }
        )
        return
    }

    AndroidView(
        modifier = modifier,
        factory = { context -> ImageView(context).apply { setScaleType(scaleType) } },
        update = { view ->
            view.scaleType = scaleType
            val key = "gif|$path|$decodeMaxDim"
            if (view.tag != key) {
                view.tag = key
                runCatching {
                    val file = File(path)
                    if (!file.exists()) {
                        view.setImageDrawable(null)
                    } else {
                        val source = ImageDecoder.createSource(file)
                        val drawable = ImageDecoder.decodeDrawable(source)
                        view.setImageDrawable(drawable)
                        if (drawable is AnimatedImageDrawable) {
                            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            view.post { runCatching { drawable.start() } }
                        }
                    }
                }.onFailure { view.setImageDrawable(null) }
            }
        }
    )
}

/** 固定宽度、按图片比例自适应高度（最高 maxHeight）的圆角图片卡片。 */
@Composable
fun EventImageCard(
    path: String,
    modifier: Modifier = Modifier,
    animateGif: Boolean = false,
    maxHeight: Dp = 420.dp
) {
    val ratio = remember(path) { ImageStore.aspectRatio(path) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(fillColor()),
        contentAlignment = Alignment.Center
    ) {
        val boxWidth = maxWidth
        val rawHeight = if (ratio > 0f) boxWidth / ratio else boxWidth * 0.66f
        val height = rawHeight.coerceAtMost(maxHeight).coerceAtLeast(120.dp)
        val width = if (ratio > 0f && rawHeight > maxHeight) (height * ratio).coerceAtMost(boxWidth) else boxWidth
        EventImageView(
            path = path,
            modifier = Modifier
                .width(width)
                .height(height),
            animateGif = animateGif,
            contentScale = ContentScale.Fit,
            decodeMaxDim = 1600
        )
    }
}
