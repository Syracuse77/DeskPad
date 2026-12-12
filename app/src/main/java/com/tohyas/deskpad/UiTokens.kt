// Copyright 2026 Paul Gratz
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modifications Copyright 2026 Tohya Sugano.
// UI Redesign for DeX Touch Pro 0.4.2.

package com.tohyas.deskpad

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import kotlin.math.roundToInt

internal object UiColors {
    const val BG_CANVAS = 0xFF0B0E14.toInt()
    const val BG_SURFACE = 0xFF131822.toInt()
    const val BG_SURFACE_ELEVATED = 0xFF181F2D.toInt()
    const val BG_SURFACE_TONAL = 0xFF1B2333.toInt()
    const val BG_SURFACE_DISABLED = 0xFF121721.toInt()
    const val BG_TERMINAL = 0xFF080B11.toInt()
    const val BG_DIALOG = 0xFF141B28.toInt()
    const val BG_TOUCHPAD = 0xFF131B2A.toInt()
    const val BG_TOUCHPAD_IDLE = 0xFF101520.toInt()

    const val HERO_COBALT_START = 0xFF152238.toInt()
    const val HERO_EMERALD_START = 0xFF0E2B25.toInt()
    const val HERO_CYAN_START = 0xFF0D273B.toInt()
    const val HERO_AMBER_START = 0xFF2A2010.toInt()
    const val HERO_CORAL_START = 0xFF2D141A.toInt()
    const val HERO_END = 0xFF111622.toInt()

    const val STROKE_SUBTLE = 0xFF222C3E.toInt()
    const val STROKE_STRONG = 0xFF2D3A52.toInt()
    const val STROKE_DISABLED = 0xFF1E2738.toInt()
    const val STROKE_COBALT = 0xFF2A4C86.toInt()
    const val STROKE_EMERALD = 0xFF1A6E56.toInt()
    const val STROKE_CYAN = 0xFF1F6B96.toInt()
    const val STROKE_AMBER = 0xFF825A16.toInt()
    const val STROKE_CORAL = 0xFF872633.toInt()

    const val TEXT_PRIMARY = 0xFFF8FAFC.toInt()
    const val TEXT_SECONDARY = 0xFFCBD5E1.toInt()
    const val TEXT_MUTED = 0xFF94A3B8.toInt()
    const val TEXT_DIM = 0xFF64748B.toInt()
    const val TEXT_DISABLED = 0xFF475569.toInt()

    const val ACCENT_COBALT = 0xFF3B82F6.toInt()
    const val ACCENT_COBALT_DARK = 0xFF2563EB.toInt()
    const val ACCENT_COBALT_SOFT = 0xFF162B4E.toInt()
    const val ACCENT_COBALT_TEXT = 0xFF93C5FD.toInt()

    const val STATE_DIRECT = 0xFF10B981.toInt()
    const val STATE_DIRECT_SOFT = 0xFF0E3128.toInt()
    const val STATE_DIRECT_TEXT = 0xFF6EE7B7.toInt()

    const val STATE_TOUCHPAD = 0xFF38BDF8.toInt()
    const val STATE_TOUCHPAD_SOFT = 0xFF0D2D42.toInt()
    const val STATE_TOUCHPAD_TEXT = 0xFF7DD3FC.toInt()

    const val STATE_WARNING = 0xFFF59E0B.toInt()
    const val STATE_WARNING_SOFT = 0xFF291F0F.toInt()
    const val STATE_WARNING_TEXT = 0xFFFCD34D.toInt()

    const val STATE_DANGER = 0xFFEF4444.toInt()
    const val STATE_DANGER_DARK = 0xFFDC2626.toInt()
    const val STATE_DANGER_SOFT = 0xFF28141A.toInt()
    const val STATE_DANGER_BADGE = 0xFF421820.toInt()
    const val STATE_DANGER_TEXT = 0xFFFCA5A5.toInt()

    const val RIPPLE_LIGHT = 0x33FFFFFF
    const val RIPPLE_BLUE = 0x3360A5FA
}

internal enum class UiTone {
    COBALT, EMERALD, CYAN, AMBER, CORAL, NEUTRAL
}

internal data class GestureRowSpec(
    val fingers: String,
    val action: String,
    val result: String,
    val danger: Boolean = false
)

internal object GestureCatalog {
    val directTouch: List<GestureRowSpec> = listOf(
        GestureRowSpec("1指", "点按 / 滑动 / 长按拖动", "原生点按、滑动和图标菜单 / 拖动"),
        GestureRowSpec("2指", "轻点", "返回"),
        GestureRowSpec("2指", "静止按住 0.5 秒 松开", "两指中点发送右键"),
        GestureRowSpec("2指", "↑ 上滑 / ↓ 下滑", "最近应用 / 主屏"),
        GestureRowSpec("2指", "← 左滑 / → 右滑", "最小化 / 关闭当前窗口", danger = true),
        GestureRowSpec("2指", "捏合 / 张开", "系统原生缩放"),
        GestureRowSpec("3指", "轻点", "应用列表"),
        GestureRowSpec("3指", "↑ 上滑 / ↓ 下滑", "最近应用 / 主屏"),
        GestureRowSpec("3指", "← 左滑 / → 右滑", "关闭外屏所有应用 / 息屏", danger = true),
        GestureRowSpec("4指", "轻点 · →/← · ↑/↓", "应用列表 · 返回 / 前进 · 放大 / 缩小")
    )

    val touchpad: List<GestureRowSpec> = listOf(
        GestureRowSpec("1指", "点按 / 滑动 / 长按拖动", "左键 / 移动指针 / 按住左键拖动"),
        GestureRowSpec("2指", "轻点", "鼠标右键"),
        GestureRowSpec("2指", "静止按住 0.75 秒 松开", "恢复默认缩放"),
        GestureRowSpec("2指", "↑ 上滑 / ↓ 下滑", "纵向滚动"),
        GestureRowSpec("2指", "← 左滑 / → 右滑", "横向滚动"),
        GestureRowSpec("2指", "捏合 / 张开", "缩小 / 放大"),
        GestureRowSpec("3指", "轻点", "返回"),
        GestureRowSpec("3指", "↑ 上滑 / ↓ 下滑", "最近应用 / 主屏"),
        GestureRowSpec("3指", "← 左滑 / → 右滑", "上一个 / 下一个应用"),
        GestureRowSpec("4指", "轻点 · →/← · ↑/↓", "应用列表 · 返回 / 前进 · 放大 / 缩小")
    )

    val directQuickPreview: List<GestureRowSpec> = listOf(
        GestureRowSpec("2指", "轻点", "返回"),
        GestureRowSpec("2指", "静止按住 0.5 秒 松开", "两指中点发送右键"),
        GestureRowSpec("2指", "← 左滑 / → 右滑", "最小化 / 关闭当前窗口", danger = true),
        GestureRowSpec("3指", "← 左滑 / → 右滑", "关闭外屏所有应用 / 息屏", danger = true)
    )

    val touchpadQuickPreview: List<GestureRowSpec> = listOf(
        GestureRowSpec("1指", "点按 / 滑动 / 长按", "左键 / 移动 / 左键拖动"),
        GestureRowSpec("2指", "轻点 / 静止 0.75 秒", "右键 / 恢复默认缩放"),
        GestureRowSpec("2指", "同向滑 / 捏合张开", "纵横滚动 / 缩小放大"),
        GestureRowSpec("3指", "轻点 / ←→ 横滑", "返回 / 切换应用")
    )
}

internal fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density
internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

internal object UiDrawables {
    fun card(
        context: Context,
        fill: Int,
        stroke: Int,
        radiusDp: Float = 18f,
        strokeWidthDp: Float = 1f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dpf(radiusDp)
        setColor(fill)
        setStroke(context.dpf(strokeWidthDp).roundToInt().coerceAtLeast(1), stroke)
    }

    fun heroGradient(
        context: Context,
        startColor: Int,
        stroke: Int,
        radiusDp: Float = 20f
    ): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(startColor, UiColors.HERO_END)
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dpf(radiusDp)
        setStroke(context.dpf(1.2f).roundToInt().coerceAtLeast(1), stroke)
    }

    fun pill(
        context: Context,
        fill: Int,
        stroke: Int = fill
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dpf(999f)
        setColor(fill)
        if (stroke != fill) {
            setStroke(context.dpf(1f).roundToInt().coerceAtLeast(1), stroke)
        }
    }

    fun dot(context: Context, color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setSize(context.dp(8), context.dp(8))
    }

    fun primaryButton(
        context: Context,
        topColor: Int = UiColors.ACCENT_COBALT,
        bottomColor: Int = UiColors.ACCENT_COBALT_DARK,
        radiusDp: Float = 14f
    ): Drawable {
        val enabled = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor)
        ).apply {
            cornerRadius = context.dpf(radiusDp)
        }
        val disabled = GradientDrawable().apply {
            cornerRadius = context.dpf(radiusDp)
            setColor(UiColors.BG_SURFACE_DISABLED)
            setStroke(context.dp(1), UiColors.STROKE_DISABLED)
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), disabled)
            addState(intArrayOf(), enabled)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = context.dpf(radiusDp)
            setColor(0xFFFFFFFF.toInt())
        }
        return RippleDrawable(ColorStateList.valueOf(UiColors.RIPPLE_LIGHT), states, mask)
    }

    fun tonalButton(
        context: Context,
        fill: Int = UiColors.BG_SURFACE_TONAL,
        stroke: Int = UiColors.STROKE_STRONG,
        radiusDp: Float = 13f
    ): Drawable {
        val enabled = GradientDrawable().apply {
            cornerRadius = context.dpf(radiusDp)
            setColor(fill)
            setStroke(context.dp(1), stroke)
        }
        val disabled = GradientDrawable().apply {
            cornerRadius = context.dpf(radiusDp)
            setColor(UiColors.BG_SURFACE_DISABLED)
            setStroke(context.dp(1), UiColors.STROKE_DISABLED)
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), disabled)
            addState(intArrayOf(), enabled)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = context.dpf(radiusDp)
            setColor(0xFFFFFFFF.toInt())
        }
        return RippleDrawable(ColorStateList.valueOf(UiColors.RIPPLE_BLUE), states, mask)
    }

    fun touchpadSurface(context: Context, active: Boolean): Drawable =
        TouchpadDotGridDrawable(context, active)
}

/**
 * Custom hardware-styled dot-matrix touchpad surface with zero bitmap allocation.
 */
internal class TouchpadDotGridDrawable(
    context: Context,
    private val active: Boolean
) : Drawable() {
    private val cornerRadius = context.dpf(16f)
    private val dotSpacing = context.dpf(16f)
    private val dotRadius = context.dpf(1.15f)
    private val strokeWidth = context.dpf(if (active) 1.5f else 1f)
    private val rect = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (active) UiColors.BG_TOUCHPAD else UiColors.BG_TOUCHPAD_IDLE
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (active) 0x5560A5FA else 0x2E64748B
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (active) UiColors.ACCENT_COBALT else UiColors.STROKE_SUBTLE
        style = Paint.Style.STROKE
        strokeWidth = this@TouchpadDotGridDrawable.strokeWidth
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val inset = strokeWidth / 2f
        rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        val save = canvas.save()
        val pad = dotSpacing
        var y = b.top + pad
        while (y < b.bottom - pad / 2f) {
            var x = b.left + pad
            while (x < b.right - pad / 2f) {
                canvas.drawCircle(x, y, dotRadius, dotPaint)
                x += dotSpacing
            }
            y += dotSpacing
        }
        canvas.restoreToCount(save)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        bgPaint.alpha = alpha
        dotPaint.alpha = alpha
        borderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
        dotPaint.colorFilter = colorFilter
        borderPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
