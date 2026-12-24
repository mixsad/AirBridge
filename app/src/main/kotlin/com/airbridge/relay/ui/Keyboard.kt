package com.airbridge.relay.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * 输入框获焦、键盘弹出时的自动滚动统一成固定时长的缓动动画。
 *
 * 系统默认的弹簧/枢轴规格会按距离改变速度并带回弹，连续切换几个输入框时看起来快慢不一。
 */
@OptIn(ExperimentalFoundationApi::class)
private object SmoothBringIntoViewSpec : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> =
        tween(durationMillis = 200, easing = FastOutSlowInEasing)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (size <= 0f || containerSize <= 0f) return 0f
        val start = offset
        val end = offset + size
        return when {
            start < 0f -> start
            end > containerSize -> end - containerSize
            else -> 0f
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideSmoothBringIntoView(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides SmoothBringIntoViewSpec,
        content = content
    )
}
