package com.airbridge.relay.ui

import android.content.Context
import android.graphics.Paint
import android.os.Build
import android.os.PowerManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.MotionDurationScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import com.airbridge.relay.R
import com.airbridge.relay.ParticleBlue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

@Composable
fun Wordmark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 与桌面图标直接复用同一枚信封。108 单位的自适应画板内，实际笔画宽 52.5，中心为 (54, 56.5)。
        val envelope = painterResource(R.drawable.ic_launcher_foreground)
        Canvas(Modifier.size(29.dp, 24.dp)) {
            val unit = size.width / 52.5f
            val edge = unit * 108f
            translate(center.x - 54f * unit, center.y - 56.5f * unit) {
                with(envelope) { draw(Size(edge, edge)) }
            }
        }
        Spacer(Modifier.width(9.dp))
        Text("AirBridge", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.85).sp,
            color = MaterialTheme.colorScheme.onBackground)
    }
}

// 保留所有粒子的当前位置和速度。切页只更新目标曲面，不重置时钟或插值起点。
private class SignalMesh(private val touch: SignalTouch) {
    private val geometry = SignalGeometry()
    private val x = FloatArray(SignalGeometry.SIZE)
    private val y = FloatArray(x.size)
    private val z = FloatArray(x.size)
    private val vx = FloatArray(x.size)
    private val vy = FloatArray(x.size)
    private val light = FloatArray(x.size)
    private val night = intArrayOf(ParticleBlue.INDIGO, ParticleBlue.ROYAL, ParticleBlue.AZURE, ParticleBlue.SKY, 0x6CE1FF, 0xB4F1FF, 0xEFFBFF)
    private val day = intArrayOf(0xB1CFFF, ParticleBlue.ICE, 0x439BFF, ParticleBlue.BLUE, ParticleBlue.DEEP, 0x2F23CE, 0x211590)
    private val bins = Array(night.size) { FloatArray(2 * x.size) }
    private val count = IntArray(bins.size)
    private val ink = Paint(0).also { it.strokeCap = Paint.Cap.BUTT }
    private var previousTime = 0L
    private var phase = 0f
    private var speed = 1f
    private var energy = 1f
    private var last: SignalForm? = null
    private var settling = 0f
    private var pitch = 0f
    private var velocity = 0f
    // 每个截面的固有频率只和列位置有关，预计算避免每帧重复三角函数。
    private val omega = FloatArray(SignalGeometry.COLS) {
        val a = it * (6.2831853f / SignalGeometry.COLS)
        12.6f + 1.65f * sin(2f * a) + .94f * cos(3f * a)
    }

    private fun followTouch(dt: Float) {
        val target = touch.pitch
        val rate = if (target == 0f) 14f else 31f
        val delta = pitch - target
        val step = (velocity + rate * delta) * dt
        val damping = exp(-rate * dt)
        pitch = target + (delta + step) * damping
        velocity = (velocity - rate * step) * damping
        if (target == 0f && abs(pitch) < .001f && abs(velocity) < .01f) {
            pitch = 0f
            velocity = 0f
        }
    }

    private fun advance(form: SignalForm, time: Long, duration: Float, span: Float) {
        val snap = last == null || duration == 0f
        val dt = if (snap || previousTime == 0L) 0f else
            ((time - previousTime) * 1e-9f).coerceIn(0f, .05f) / duration.coerceAtLeast(.2f)
        previousTime = time
        if (last != form) {
            settling = if (snap) 0f else .8f
            last = form
        }
        settling = (settling - dt).coerceAtLeast(0f)
        val follow = if (snap) 1f else 1f - exp(-5.6f * dt)
        energy += (form.energy - energy) * follow
        speed += (form.speed - speed) * follow
        phase += .465f * dt * speed
        geometry.project(form, phase, span)
        if (snap) {
            geometry.x.copyInto(x)
            geometry.y.copyInto(y)
            geometry.depth.copyInto(z)
            pitch = 0f
            velocity = 0f
            geometry.light.copyInto(light)
            vx.fill(0f)
            vy.fill(0f)
            return
        }
        if (dt <= 0f) return
        followTouch(dt)
        // 逐截面使用临界阻尼弹簧的解析解，保留转向瞬间的速度，帧率变化不会导致弹跳。
        val blend = 1f - exp(-8.5f * dt)
        for (i in 0 until SignalGeometry.COLS) {
            val w = omega[i]
            val damp = exp(-w * dt)
            val start = i * SignalGeometry.ROWS
            for (k in start until start + SignalGeometry.ROWS) {
                val dx = x[k] - geometry.x[k]
                val dy = y[k] - geometry.y[k]
                val bx = (vx[k] + w * dx) * dt
                val by = (vy[k] + w * dy) * dt
                x[k] = geometry.x[k] + (dx + bx) * damp
                y[k] = geometry.y[k] + (dy + by) * damp
                vx[k] = (vx[k] - w * bx) * damp
                vy[k] = (vy[k] - w * by) * damp
                z[k] += (geometry.depth[k] - z[k]) * blend
                light[k] += (geometry.light[k] - light[k]) * blend
            }
        }
    }

    fun render(canvas: android.graphics.Canvas, w: Float, h: Float, form: SignalForm,
               dark: Float, time: Long, duration: Float, softness: Float) {
        val base = min(w * .39f, h * .484f)
        if (base <= 0f) return
        advance(form, time, duration, min(1.65f, w * .427f / base))
        // 仰角最大时也给漏斗上缘和结的下沿留出余量。
        val size = base * (1f - .04f * pitch * pitch)
        count.fill(0)
        // 以粒子自身的深度绕水平轴旋转，保留零角度下的原投影。
        // 三角函数和整体位移只算一次，手势停止后走原来的平面投影路径。
        val angle = pitch * .196f
        val sinPitch = sin(angle)
        val cosPitch = cos(angle)
        val drift = pitch * .047f
        for (n in x.indices) {
            val k = (light[n] * bins.size).toInt().coerceIn(0, bins.lastIndex)
            val i = count[k]
            if (angle == 0f) {
                bins[k][i] = x[n] * size
                bins[k][i + 1] = y[n] * size
            } else {
                val newZ = z[n] * cosPitch - y[n] * sinPitch
                val perspective = size * (1f + .095f * (newZ - z[n]))
                bins[k][i] = x[n] * perspective
                bins[k][i + 1] = (y[n] * cosPitch + z[n] * sinPitch + drift) * perspective
            }
            count[k] = i + 2
        }
        canvas.save()
        canvas.translate(w * .5f, h * .49f)
        val gray = mixRgb(0x647083, 0xADB7D4, dark)
        val unit = (size / 112f).coerceAtLeast(.83f)
        // Android 8–11 没有 RenderEffect，摊开点的覆盖范围并降低单点亮度。
        val spread = 1f + softness * 1.35f
        val normalization = 1f / (spread * spread)
        for (k in bins.indices) {
            if (count[k] == 0) continue
            val level = k.toFloat() / bins.lastIndex
            val rgb = mixRgb(day[k], night[k], dark)
            val p = energy
            ink.color = android.graphics.Color.argb(
                ((.46f + p * .54f) * (67 + 180 * level) * normalization).toInt(),
                (((gray shr 16) and 255) * (1-p) + ((rgb shr 16) and 255) * p).toInt(),
                (((gray shr 8) and 255) * (1-p) + ((rgb shr 8) and 255) * p).toInt(),
                ((gray and 255) * (1-p) + (rgb and 255) * p).toInt()
            )
            ink.strokeWidth = unit * (1.11f + level * .72f) * spread
            canvas.drawPoints(bins[k], 0, count[k], ink)
        }
        canvas.restore()
    }
}

private fun mixRgb(light: Int, dark: Int, t: Float): Int {
    if (t <= 0f) return light
    if (t >= 1f) return dark
    val lr = (light shr 16) and 255
    val lg = (light shr 8) and 255
    val lb = light and 255
    val r = (lr + (((dark shr 16) and 255) - lr) * t).roundToInt()
    val g = (lg + (((dark shr 8) and 255) - lg) * t).roundToInt()
    val b = (lb + ((dark and 255) - lb) * t).roundToInt()
    return (r shl 16) or (g shl 8) or b
}

@Composable
internal fun SignalField(form: SignalForm, touch: SignalTouch, modifier: Modifier) {
    // 过渡中的深浅比例，粒子与光晕跟着界面一起变亮或变暗。
    val dark = themeAmount()
    val mesh = remember(touch) { SignalMesh(touch) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clock = remember { mutableLongStateOf(0L) }
    val scale = remember { mutableFloatStateOf(1f) }
    val depth = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val effects = remember(density) {
        if (Build.VERSION.SDK_INT >= 31) {
            val maxRadius = with(density) { 2.6.dp.toPx() }
            // 缓存各档，滚动帧内不反复分配滤镜。零位不启用离屏模糊。
            Array<RenderEffect?>(25) { i ->
                val radius = maxRadius * i / 24f
                if (i == 0) null else BlurEffect(radius, radius, TileMode.Decal)
            }
        } else null
    }
    // 光晕只跟尺寸和明暗有关，缓存起来避免每帧新建渐变画刷。
    val halo = remember { HaloBrushCache() }
    val context = LocalContext.current
    val powerManager = remember(context) {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val currentForm = rememberUpdatedState(form)
    LaunchedEffect(lifecycle, touch) {
        val duration = coroutineContext[MotionDurationScale]
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previous = 0L
            var lastForm = form
            var activeUntil = 0L
            while (true) {
                withFrameNanos { frame ->
                    val speed = duration?.scaleFactor ?: 1f
                    if (scale.floatValue != speed) scale.floatValue = speed
                    // 粒子是缓慢流动的氛围背景，没必要跟随 120Hz 满帧重算 1 万多个点：
                    // 交互、转场和形态切换时最多 60fps，静止后降到 30fps；省电模式始终 30fps。
                    val interacting = abs(touch.pitch) > .001f || touch.recession > .01f
                    if (currentForm.value != lastForm) {
                        lastForm = currentForm.value
                        activeUntil = maxOf(activeUntil, frame + 900_000_000L)
                    }
                    if (interacting) activeUntil = frame + 400_000_000L
                    val powerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
                    val idle = frame > activeUntil
                    // 交互帧预算取 10ms：60Hz 屏满帧 60fps，90Hz 屏满帧 90fps，
                    // 120Hz 屏按每两帧一次约 60fps，144Hz 屏约 72fps，避免固定阈值让 90Hz 掉到 45fps。
                    val minInterval = if (powerSave || idle) 32_000_000L else 10_000_000L
                    if (previous != 0L && frame - previous < minInterval) return@withFrameNanos
                    // 快速甩动时优先保护文字对比度，回到顶部后柔和恢复清晰度。
                    val wanted = touch.recession
                    val current = depth.floatValue
                    val dt = if (previous == 0L) 0f else ((frame - previous) * 1e-9f).coerceIn(0f, .06f)
                    previous = frame
                    val rate = if (wanted > current) 34f else 17f
                    val next = if (speed == 0f || dt == 0f || abs(wanted - current) < .001f) wanted else
                        (current + (wanted - current) * (1f - exp(-rate * dt))).coerceAtLeast(wanted - .16f)
                    if (next != current) depth.floatValue = next
                    // 仅尊重系统「移除动画」；其余时间按上面的帧预算更新画布时钟。
                    if (speed > 0f) clock.longValue = frame
                }
            }
        }
    }
    // 只有粒子画布参与景深合成。渲染顺序为页面底色、后退的粒子、原生前景内容。
    Canvas(modifier.graphicsLayer {
        val d = depth.floatValue
        scaleX = 1f - .15f * d
        scaleY = scaleX
        alpha = 1f - mixFloat(.76f, .70f, dark) * d
        renderEffect = effects?.let { it[(d * it.lastIndex).roundToInt()] }
    }) {
        val r = min(size.width, size.height) * .5f
        if (r > 0f) {
            drawCircle(halo.brush(size.width, size.height, dark), r)
            drawIntoCanvas {
                mesh.render(it.nativeCanvas, size.width, size.height, form, dark, clock.longValue,
                    scale.floatValue, if (effects == null) depth.floatValue else 0f)
            }
        }
    }
}

private class HaloBrushCache {
    private var width = -1f
    private var height = -1f
    private var dark = 0f
    private var cached: Brush? = null

    fun brush(width: Float, height: Float, dark: Float): Brush {
        if (cached == null || width != this.width || height != this.height || dark != this.dark) {
            this.width = width
            this.height = height
            this.dark = dark
            val center = androidx.compose.ui.geometry.Offset(width * .5f, height * .5f)
            val radius = min(width, height) * .5f
            val halo = mixColor(Color(0xFF4888FF), Color(0xFF184AFF), dark)
            cached = Brush.radialGradient(
                listOf(halo.copy(alpha = mixFloat(.09f, .16f, dark)), halo.copy(alpha = 0f)),
                center, radius
            )
        }
        return cached!!
    }
}
