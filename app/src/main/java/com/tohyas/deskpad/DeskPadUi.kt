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

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal enum class AppControlState {
    SERVICE_STARTING,
    DIRECT_ACTIVE,
    TOUCHPAD_ACTIVE,
    SHIZUKU_NOT_RUNNING,
    SHIZUKU_CONNECTING,
    SHIZUKU_NEED_AUTH,
    NO_EXTERNAL_DISPLAY,
    MULTI_EXTERNAL_DISPLAY,
    READY
}

internal data class UiSnapshot(
    val controlState: AppControlState,
    val shizukuConnected: Boolean,
    val shizukuStatusText: String,
    val shizukuError: String?,
    val externalDisplays: List<Display>,
    val primaryDisplayLabel: String?,
    val padRunning: Boolean,
    val padStatusText: String,
    val padAlertMessage: String?,
    val manualMouseEnabled: Boolean,
    val manualMouseStatus: String,
    val manualMouseDeviceName: String?,
    val leftEnabled: Boolean,
    val rightEnabled: Boolean,
    val dragEnabled: Boolean,
    val dragLabel: String,
    val dragHeld: Boolean,
    val diagnosisText: String
)

internal class DeskPadUi(
    private val activity: Activity,
    private val onConnectShizuku: () -> Unit,
    private val onEnableDirect: () -> Unit,
    private val onEnableTouchpad: () -> Unit,
    private val onRestoreTouch: () -> Unit,
    private val onStartUinput: () -> Unit,
    private val onStartUhid: () -> Unit,
    private val onStopVirtualMouse: () -> Unit,
    private val onLeftClick: () -> Unit,
    private val onRightClick: () -> Unit,
    private val onToggleDrag: () -> Unit,
    private val onRefresh: () -> Unit,
    private val onCopyDiagnosis: () -> Unit,
    private val onPadTouch: (View, MotionEvent) -> Boolean
) {
    val rootScroll: ScrollView
    val pad: TextView
    val leftButton: Button
    val rightButton: Button
    val dragButton: Button
    val diagnosisView: TextView

    var advancedExpanded: Boolean = false
        private set
    var gestureTabDirect: Boolean = true
        private set

    private val pageContainer: LinearLayout
    private val responsiveHost: LinearLayout
    private val leftColumn: LinearLayout
    private val rightColumn: LinearLayout
    private var isTwoPane = false
    private var isCompactWidth = false

    // Top bar
    private val headerStatusBadge: TextView

    // Hero card views
    private val heroCard: LinearLayout
    private val heroStatusPill: TextView
    private val heroStatusDot: View
    private val heroStatusRow: LinearLayout
    private val heroTitle: TextView
    private val heroSubtitle: TextView
    private val touchpadPauseBanner: TextView
    private val alertBanner: TextView
    private val heroPrimaryButton: Button
    private val heroSecondaryButton: Button
    private val heroAuxiliaryRow: LinearLayout
    private val heroAuxDirectButton: Button
    private val heroAuxTouchpadButton: Button

    // Telemetry views
    private val shizukuCard: LinearLayout
    private val shizukuDot: View
    private val shizukuValue: TextView
    private val shizukuMeta: TextView
    private val displayCard: LinearLayout
    private val displayDot: View
    private val displayValue: TextView
    private val displayMeta: TextView

    // Gesture card views
    private val gestureCard: LinearLayout
    private val gestureCardTitle: TextView
    private val gestureTabRow: LinearLayout
    private val gestureTabDirectBtn: TextView
    private val gestureTabPadBtn: TextView
    private val gestureRowsContainer: LinearLayout

    // Advanced collapsible section
    private val advancedHeader: LinearLayout
    private val advancedSummary: TextView
    private val advancedPill: TextView
    private val advancedChevron: ImageView
    private val advancedBody: LinearLayout
    private val manualStatusBadge: TextView
    private val uinputButton: Button
    private val uhidButton: Button
    private val stopMouseButton: Button

    private var lastSnapshot: UiSnapshot? = null

    init {
        pageContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiColors.BG_CANVAS)
        }

        rootScroll = ScrollView(activity).apply {
            isFillViewport = true
            setBackgroundColor(UiColors.BG_CANVAS)
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(pageContainer, ViewGroup.LayoutParams(-1, -2))
        }

        // 1. Top App Bar
        headerStatusBadge = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(4))
            visibility = View.GONE
        }
        pageContainer.addView(buildTopBar(), lpMatchWrap(bottom = 12))

        // 2. Responsive container (1-pane vertical < 600dp, 2-pane horizontal >= 600dp)
        responsiveHost = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        leftColumn = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        rightColumn = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        pageContainer.addView(responsiveHost, lpMatchWrap())

        // 3. Hero Card
        heroStatusDot = View(activity)
        heroStatusPill = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        heroStatusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(4))
            addView(heroStatusDot, LinearLayout.LayoutParams(activity.dp(7), activity.dp(7)).apply {
                marginEnd = activity.dp(6)
            })
            addView(heroStatusPill)
        }
        heroTitle = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
            setLineSpacing(activity.dpf(2f), 1f)
        }
        heroSubtitle = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(UiColors.TEXT_MUTED)
            setLineSpacing(activity.dpf(3f), 1f)
        }
        touchpadPauseBanner = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiColors.STATE_WARNING_TEXT)
            setLineSpacing(activity.dpf(2f), 1f)
            background = UiDrawables.card(activity, UiColors.STATE_WARNING_SOFT, UiColors.STROKE_AMBER, 12f)
            setPadding(activity.dp(12), activity.dp(9), activity.dp(12), activity.dp(9))
            text = "提示：外屏手指直触当前已暂停，全屏作为光标触控板运行。随时可恢复普通触摸。"
            visibility = View.GONE
        }
        alertBanner = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiColors.STATE_DANGER_TEXT)
            setLineSpacing(activity.dpf(2f), 1f)
            background = UiDrawables.card(activity, UiColors.STATE_DANGER_SOFT, UiColors.STROKE_CORAL, 14f)
            setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10))
            visibility = View.GONE
        }
        heroPrimaryButton = styledButton("", primary = true)
        heroSecondaryButton = styledButton("", primary = false)

        heroAuxDirectButton = styledButton("原生直触增强", primary = false)
        heroAuxTouchpadButton = styledButton("外屏触控板", primary = false)
        heroAuxiliaryRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            addView(heroAuxDirectButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
            addView(heroAuxTouchpadButton, LinearLayout.LayoutParams(0, -2, 1f))
        }

        heroCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16))
            addView(heroStatusRow, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = activity.dp(10) })
            addView(heroTitle, lpMatchWrap(bottom = 5))
            addView(heroSubtitle, lpMatchWrap(bottom = 12))
            addView(touchpadPauseBanner, lpMatchWrap(bottom = 12))
            addView(heroPrimaryButton, lpMatchWrap(bottom = 9))
            addView(heroSecondaryButton, lpMatchWrap())
            addView(heroAuxiliaryRow, lpMatchWrap(top = 8))
        }
        leftColumn.addView(heroCard, lpMatchWrap(bottom = 12))
        leftColumn.addView(alertBanner, lpMatchWrap(bottom = 12))

        // 4. Hardware Telemetry 2-Card Strip (Shizuku + External Display)
        shizukuDot = View(activity)
        shizukuValue = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        shizukuMeta = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(UiColors.TEXT_DIM)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        shizukuCard = buildTelemetryCard("Shizuku 服务", shizukuDot, shizukuValue, shizukuMeta) {
            if (lastSnapshot?.shizukuConnected != true) onConnectShizuku() else onRefresh()
        }

        displayDot = View(activity)
        displayValue = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        displayMeta = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(UiColors.TEXT_DIM)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        displayCard = buildTelemetryCard("DeX 外接屏", displayDot, displayValue, displayMeta) {
            onRefresh()
        }

        val telemetryRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(shizukuCard, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = activity.dp(10) })
            addView(displayCard, LinearLayout.LayoutParams(0, -1, 1f))
        }
        leftColumn.addView(telemetryRow, lpMatchWrap(bottom = 12))

        // 5. Gesture Quick Reference Card (Expands to full interactive 2-mode table on wide DeX window)
        gestureCardTitle = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
        }
        val gestureMoreLink = TextView(activity).apply {
            text = "完整说明 ›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.ACCENT_COBALT_TEXT)
            minimumHeight = activity.dp(48)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(activity.dp(8), 0, activity.dp(2), 0)
            setOnClickListener { showGestureDialog(gestureTabDirect) }
        }
        val gestureHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(gestureCardTitle, LinearLayout.LayoutParams(0, -2, 1f))
            addView(gestureMoreLink)
        }

        gestureTabDirectBtn = buildSegTab("原生直触增强") {
            gestureTabDirect = true
            renderGesturePreview()
        }
        gestureTabPadBtn = buildSegTab("触控板模式") {
            gestureTabDirect = false
            renderGesturePreview()
        }
        gestureTabRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiDrawables.card(activity, UiColors.BG_TERMINAL, UiColors.STROKE_SUBTLE, 12f)
            setPadding(activity.dp(3), activity.dp(3), activity.dp(3), activity.dp(3))
            addView(gestureTabDirectBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(4) })
            addView(gestureTabPadBtn, LinearLayout.LayoutParams(0, -2, 1f))
        }
        gestureRowsContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        gestureCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiDrawables.card(activity, UiColors.BG_SURFACE, UiColors.STROKE_SUBTLE, 18f)
            setPadding(activity.dp(14), activity.dp(10), activity.dp(14), activity.dp(14))
            addView(gestureHeader, lpMatchWrap(bottom = 6))
            addView(gestureTabRow, lpMatchWrap(bottom = 10))
            addView(gestureRowsContainer, lpMatchWrap())
        }
        rightColumn.addView(gestureCard, lpMatchWrap(bottom = 12))

        // 6. Collapsible Advanced Settings (Manual Virtual Mouse + Phone Touchpad + Diagnostics)
        advancedSummary = TextView(activity).apply {
            text = "手机手动虚拟鼠标、独立触控区与硬件诊断日志"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(UiColors.TEXT_DIM)
        }
        advancedPill = TextView(activity).apply {
            text = "已折叠"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_MUTED)
            background = UiDrawables.pill(activity, UiColors.BG_SURFACE_TONAL)
            setPadding(activity.dp(8), activity.dp(3), activity.dp(8), activity.dp(3))
        }
        advancedChevron = ImageView(activity).apply {
            setImageResource(R.drawable.ic_chevron_down)
        }
        val advTitleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(activity).apply {
                text = "高级设置 · 手动测试与诊断"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(UiColors.TEXT_SECONDARY)
            })
            addView(advancedSummary, lpMatchWrap(top = 2))
        }
        advancedHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dp(56)
            background = UiDrawables.card(activity, UiColors.BG_SURFACE, UiColors.STROKE_SUBTLE, 16f)
            setPadding(activity.dp(14), activity.dp(12), activity.dp(14), activity.dp(12))
            addView(advTitleCol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
            addView(advancedPill, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = activity.dp(8) })
            addView(advancedChevron, LinearLayout.LayoutParams(activity.dp(18), activity.dp(18)))
            setOnClickListener { setAdvancedExpanded(!advancedExpanded) }
        }

        manualStatusBadge = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_MUTED)
        }
        uinputButton = styledButton("启动 uinput", primary = false).apply {
            setOnClickListener { onStartUinput() }
        }
        uhidButton = styledButton("启动 UHID", primary = false).apply {
            setOnClickListener { onStartUhid() }
        }
        // Phone touchpad view: strictly preserves direct OnTouchListener -> trackFinger
        pad = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_SECONDARY)
            setLineSpacing(activity.dpf(4f), 1f)
            text = "手机独立触控区\n单指移动 · 双指滚动 / 捏合缩放"
            background = UiDrawables.touchpadSurface(activity, active = false)
            setPadding(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12))
            setOnTouchListener { view, event -> onPadTouch(view, event) }
        }
        leftButton = styledButton("左键", primary = false).apply {
            setOnClickListener { onLeftClick() }
        }
        rightButton = styledButton("右键", primary = false).apply {
            setOnClickListener { onRightClick() }
        }
        dragButton = styledButton("按住左键拖动", primary = false).apply {
            setOnClickListener { onToggleDrag() }
        }
        stopMouseButton = styledButton("停止虚拟鼠标（仅停止手机测试）", primary = false).apply {
            background = UiDrawables.tonalButton(activity, UiColors.STATE_DANGER_SOFT, UiColors.STROKE_CORAL, 13f)
            setTextColor(UiColors.STATE_DANGER_TEXT)
            setOnClickListener { onStopVirtualMouse() }
        }

        val manualMouseCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiDrawables.card(activity, UiColors.BG_SURFACE, UiColors.STROKE_SUBTLE, 18f)
            setPadding(activity.dp(14), activity.dp(14), activity.dp(14), activity.dp(14))
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(activity).apply {
                    text = "手机端手动虚拟鼠标"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(UiColors.TEXT_PRIMARY)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(manualStatusBadge)
            }, lpMatchWrap(bottom = 4))
            addView(TextView(activity).apply {
                text = "独立于外屏整屏手势；页面退到后台时自动释放虚拟鼠标。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(UiColors.TEXT_DIM)
            }, lpMatchWrap(bottom = 10))
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(uinputButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
                addView(uhidButton, LinearLayout.LayoutParams(0, -2, 1f))
            }, lpMatchWrap(bottom = 10))
            addView(pad, LinearLayout.LayoutParams(-1, activity.dp(156)).apply { bottomMargin = activity.dp(10) })
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(leftButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
                addView(rightButton, LinearLayout.LayoutParams(0, -2, 1f))
            }, lpMatchWrap(bottom = 8))
            addView(dragButton, lpMatchWrap(bottom = 8))
            addView(stopMouseButton, lpMatchWrap())
        }

        diagnosisView = TextView(activity).apply {
            setTextIsSelectable(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTextColor(UiColors.TEXT_SECONDARY)
            setLineSpacing(activity.dpf(3f), 1f)
            background = UiDrawables.card(activity, UiColors.BG_TERMINAL, UiColors.STROKE_SUBTLE, 12f)
            setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10))
        }
        val refreshDiagBtn = buildSmallActionChip("刷新", R.drawable.ic_refresh, UiColors.TEXT_SECONDARY) {
            onRefresh()
        }
        val copyDiagBtn = buildSmallActionChip("复制诊断", R.drawable.ic_copy, UiColors.ACCENT_COBALT_TEXT) {
            onCopyDiagnosis()
        }
        val diagnosticsCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiDrawables.card(activity, UiColors.BG_SURFACE, UiColors.STROKE_SUBTLE, 18f)
            setPadding(activity.dp(14), activity.dp(14), activity.dp(14), activity.dp(14))
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(activity).apply {
                    text = "硬件与路由诊断"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(UiColors.TEXT_PRIMARY)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(refreshDiagBtn, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = activity.dp(8) })
                addView(copyDiagBtn)
            }, lpMatchWrap(bottom = 10))
            addView(diagnosisView, lpMatchWrap())
        }

        advancedBody = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(manualMouseCard, lpMatchWrap(top = 10, bottom = 10))
            addView(diagnosticsCard, lpMatchWrap())
        }

        val advancedSection = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(advancedHeader, lpMatchWrap())
            addView(advancedBody, lpMatchWrap())
        }
        rightColumn.addView(advancedSection, lpMatchWrap())

        // WindowInsets avoidance (system bars + display cutout)
        activity.window.setDecorFitsSystemWindows(false)
        rootScroll.setOnApplyWindowInsetsListener { view, insets ->
            val edges = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom)
            insets
        }

        // Dynamic layout adaptation for portrait / 360dp narrow / landscape / Samsung DeX resizable windows
        applyResponsiveLayout(activity.resources.configuration.screenWidthDp)
        rootScroll.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            val widthPx = right - left
            val oldWidthPx = oldRight - oldLeft
            if (widthPx > 0 && widthPx != oldWidthPx) {
                val widthDp = (widthPx / activity.resources.displayMetrics.density).toInt()
                applyResponsiveLayout(widthDp)
            }
        }
        renderGesturePreview()
    }

    fun restoreState(expanded: Boolean, tabDirect: Boolean) {
        gestureTabDirect = tabDirect
        setAdvancedExpanded(expanded)
        renderGesturePreview()
    }

    fun setAdvancedExpanded(expanded: Boolean) {
        advancedExpanded = expanded
        advancedBody.visibility = if (expanded) View.VISIBLE else View.GONE
        advancedChevron.setImageResource(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down)
        advancedHeader.background = UiDrawables.card(
            activity,
            UiColors.BG_SURFACE,
            if (expanded) UiColors.STROKE_COBALT else UiColors.STROKE_SUBTLE,
            16f
        )
        updateAdvancedPill()
    }

    private fun updateAdvancedPill() {
        val snap = lastSnapshot
        val text: String
        val active: Boolean
        when {
            advancedExpanded -> {
                text = "已展开"
                active = true
            }
            snap?.manualMouseEnabled == true -> {
                text = "测试中"
                active = true
            }
            snap?.padRunning == true -> {
                text = "外屏占用"
                active = false
            }
            else -> {
                text = "已折叠"
                active = false
            }
        }
        advancedPill.text = text
        advancedPill.setTextColor(if (active) UiColors.ACCENT_COBALT_TEXT else UiColors.TEXT_MUTED)
        advancedPill.background = UiDrawables.pill(
            activity,
            if (active) UiColors.ACCENT_COBALT_SOFT else UiColors.BG_SURFACE_TONAL
        )
    }

    private fun applyResponsiveLayout(widthDp: Int) {
        val wantTwoPane = widthDp >= 600
        val wantCompact = widthDp < 372
        if (responsiveHost.childCount > 0 && wantTwoPane == isTwoPane && wantCompact == isCompactWidth) return

        isTwoPane = wantTwoPane
        isCompactWidth = wantCompact

        val padH = when {
            wantTwoPane -> activity.dp(24)
            wantCompact -> activity.dp(12)
            else -> activity.dp(16)
        }
        pageContainer.setPadding(padH, activity.dp(12), padH, activity.dp(20))

        (leftColumn.parent as? ViewGroup)?.removeView(leftColumn)
        (rightColumn.parent as? ViewGroup)?.removeView(rightColumn)
        responsiveHost.removeAllViews()

        if (wantTwoPane) {
            responsiveHost.orientation = LinearLayout.HORIZONTAL
            responsiveHost.addView(leftColumn, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginEnd = activity.dp(16)
            })
            responsiveHost.addView(rightColumn, LinearLayout.LayoutParams(0, -2, 1f))
        } else {
            responsiveHost.orientation = LinearLayout.VERTICAL
            responsiveHost.addView(leftColumn, lpMatchWrap())
            responsiveHost.addView(rightColumn, lpMatchWrap())
        }
        renderGesturePreview()
        lastSnapshot?.let(::renderHeaderBadge)
    }

    fun render(snapshot: UiSnapshot) {
        val modeChanged = lastSnapshot?.controlState != snapshot.controlState
        lastSnapshot = snapshot

        // Auto-sync gesture preview tab when an external mode becomes active
        if (modeChanged && snapshot.controlState == AppControlState.DIRECT_ACTIVE && !gestureTabDirect) {
            gestureTabDirect = true
            renderGesturePreview()
        } else if (modeChanged && snapshot.controlState == AppControlState.TOUCHPAD_ACTIVE && gestureTabDirect) {
            gestureTabDirect = false
            renderGesturePreview()
        }

        // Top bar inline badge on wide window
        renderHeaderBadge(snapshot)

        // Hero Section
        renderHero(snapshot)

        // Alert / failure / disconnect banner
        if (!snapshot.padAlertMessage.isNullOrBlank()) {
            alertBanner.text = "上次外屏服务状态：${snapshot.padAlertMessage}"
            alertBanner.visibility = View.VISIBLE
        } else {
            alertBanner.visibility = View.GONE
        }

        // Hardware Telemetry cards
        renderTelemetry(snapshot)

        // Advanced panel controls
        manualStatusBadge.text = snapshot.manualMouseStatus
        manualStatusBadge.setTextColor(
            if (snapshot.manualMouseEnabled) UiColors.STATE_DIRECT_TEXT else UiColors.TEXT_MUTED
        )

        val uinputActive = snapshot.manualMouseDeviceName?.contains("uinput", ignoreCase = true) == true
        val uhidActive = snapshot.manualMouseDeviceName?.contains("UHID", ignoreCase = true) == true
        uinputButton.text = if (uinputActive) "uinput · 运行中" else "启动 uinput"
        uhidButton.text = if (uhidActive) "UHID · 运行中" else "启动 UHID"
        uinputButton.background = UiDrawables.tonalButton(
            activity,
            if (uinputActive) UiColors.ACCENT_COBALT_SOFT else UiColors.BG_SURFACE_TONAL,
            if (uinputActive) UiColors.ACCENT_COBALT else UiColors.STROKE_STRONG
        )
        uhidButton.background = UiDrawables.tonalButton(
            activity,
            if (uhidActive) UiColors.ACCENT_COBALT_SOFT else UiColors.BG_SURFACE_TONAL,
            if (uhidActive) UiColors.ACCENT_COBALT else UiColors.STROKE_STRONG
        )

        pad.isEnabled = snapshot.manualMouseEnabled
        pad.background = UiDrawables.touchpadSurface(activity, active = snapshot.manualMouseEnabled)
        pad.setTextColor(if (snapshot.manualMouseEnabled) UiColors.TEXT_PRIMARY else UiColors.TEXT_DIM)
        pad.text = if (snapshot.manualMouseEnabled) {
            "手机独立触控区（已激活）\n单指移动 · 双指滚动 / 捏合缩放"
        } else {
            "手机独立触控区（未启用）\n请先点击上方启动 uinput 或 UHID"
        }

        leftButton.isEnabled = snapshot.leftEnabled
        rightButton.isEnabled = snapshot.rightEnabled
        dragButton.isEnabled = snapshot.dragEnabled
        dragButton.text = snapshot.dragLabel
        dragButton.background = UiDrawables.tonalButton(
            activity,
            if (snapshot.dragHeld) UiColors.STATE_DIRECT_SOFT else UiColors.BG_SURFACE_TONAL,
            if (snapshot.dragHeld) UiColors.STATE_DIRECT else UiColors.STROKE_STRONG
        )
        dragButton.setTextColor(
            when {
                !snapshot.dragEnabled -> UiColors.TEXT_DISABLED
                snapshot.dragHeld -> UiColors.STATE_DIRECT_TEXT
                else -> UiColors.TEXT_PRIMARY
            }
        )
        leftButton.setTextColor(if (snapshot.leftEnabled) UiColors.TEXT_PRIMARY else UiColors.TEXT_DISABLED)
        rightButton.setTextColor(if (snapshot.rightEnabled) UiColors.TEXT_PRIMARY else UiColors.TEXT_DISABLED)

        diagnosisView.text = snapshot.diagnosisText
        updateAdvancedPill()
    }

    private fun renderHeaderBadge(snapshot: UiSnapshot) {
        if (!isTwoPane) {
            headerStatusBadge.visibility = View.GONE
            return
        }
        val (label, bg, fg) = when (snapshot.controlState) {
            AppControlState.DIRECT_ACTIVE -> Triple("原生直触运行中", UiColors.STATE_DIRECT_SOFT, UiColors.STATE_DIRECT_TEXT)
            AppControlState.TOUCHPAD_ACTIVE -> Triple("触控板运行中", UiColors.STATE_TOUCHPAD_SOFT, UiColors.STATE_TOUCHPAD_TEXT)
            AppControlState.SERVICE_STARTING -> Triple("服务启动中", UiColors.STATE_WARNING_SOFT, UiColors.STATE_WARNING_TEXT)
            AppControlState.READY -> Triple("已就绪", UiColors.ACCENT_COBALT_SOFT, UiColors.ACCENT_COBALT_TEXT)
            else -> Triple("待就绪", UiColors.STATE_DANGER_SOFT, UiColors.STATE_DANGER_TEXT)
        }
        headerStatusBadge.text = label
        headerStatusBadge.setTextColor(fg)
        headerStatusBadge.background = UiDrawables.pill(activity, bg)
        headerStatusBadge.visibility = View.VISIBLE
    }

    private fun renderHero(snapshot: UiSnapshot) {
        touchpadPauseBanner.visibility = View.GONE
        heroSecondaryButton.visibility = View.GONE
        heroAuxiliaryRow.visibility = View.GONE

        when (snapshot.controlState) {
            AppControlState.DIRECT_ACTIVE -> {
                styleHeroTone(UiTone.EMERALD, "运行中 · 原生直触增强")
                heroTitle.text = "外屏原生直触增强已生效"
                heroSubtitle.text = "实时状态：${snapshot.padStatusText}\n可随时通过下方按钮或系统通知栏恢复普通触摸。"
                configureDangerButton(heroPrimaryButton, "恢复原生触摸", onRestoreTouch)
            }

            AppControlState.TOUCHPAD_ACTIVE -> {
                styleHeroTone(UiTone.CYAN, "运行中 · 外屏触控板")
                heroTitle.text = "外屏已切换为触控板模式"
                heroSubtitle.text = "实时状态：${snapshot.padStatusText}"
                touchpadPauseBanner.visibility = View.VISIBLE
                configureDangerButton(heroPrimaryButton, "恢复原生触摸", onRestoreTouch)
            }

            AppControlState.SERVICE_STARTING -> {
                styleHeroTone(UiTone.AMBER, "服务启动中 · 尚未就绪")
                heroTitle.text = "正在接管外屏输入…"
                heroSubtitle.text = "实时状态：${snapshot.padStatusText}（请暂时将手指移开外屏，等待系统就绪反馈）"
                configureTonalButton(heroPrimaryButton, "取消并恢复原生触摸", UiColors.STATE_DANGER_SOFT, UiColors.STROKE_CORAL, UiColors.STATE_DANGER_TEXT, onRestoreTouch)
            }

            AppControlState.SHIZUKU_NOT_RUNNING,
            AppControlState.SHIZUKU_NEED_AUTH,
            AppControlState.SHIZUKU_CONNECTING -> {
                val pillText = when (snapshot.controlState) {
                    AppControlState.SHIZUKU_CONNECTING -> "Shizuku 连接中…"
                    AppControlState.SHIZUKU_NEED_AUTH -> "Shizuku 待授权 / 未连接"
                    else -> "Shizuku 未启动"
                }
                val tone = if (snapshot.controlState == AppControlState.SHIZUKU_CONNECTING) UiTone.AMBER else UiTone.CORAL
                styleHeroTone(tone, pillText)
                heroTitle.text = when (snapshot.controlState) {
                    AppControlState.SHIZUKU_CONNECTING -> "正在连接 Shizuku 用户服务"
                    AppControlState.SHIZUKU_NEED_AUTH -> "请连接并授权 Shizuku"
                    else -> "请先启动 Shizuku 服务"
                }
                heroSubtitle.text = "当前状态：${snapshot.shizukuStatusText}\n连接 Shizuku 后即可一键开启原生直触增强或外屏触控板。"
                configurePrimaryButton(heroPrimaryButton, "连接 Shizuku", onConnectShizuku)
                heroAuxiliaryRow.visibility = View.VISIBLE
                bindDisabledAuxButtons(snapshot)
            }

            AppControlState.NO_EXTERNAL_DISPLAY,
            AppControlState.MULTI_EXTERNAL_DISPLAY -> {
                val multi = snapshot.controlState == AppControlState.MULTI_EXTERNAL_DISPLAY
                styleHeroTone(UiTone.AMBER, if (multi) "检测到多块外屏" else "未检测到 DeX 外屏")
                heroTitle.text = if (multi) "请仅保留一块 DeX 外接屏" else "请连接外接触摸屏并启动 DeX"
                heroSubtitle.text = if (multi) {
                    "当前检测到 ${snapshot.externalDisplays.size} 块外屏。原生直触增强与外屏触控板要求恰好连接一块外屏。"
                } else {
                    "请通过 Type-C 连接 Wacom 触摸屏并开启 DeX。"
                }
                configurePrimaryButton(heroPrimaryButton, "重新检测外屏", onRefresh)
                heroAuxiliaryRow.visibility = View.VISIBLE
                bindDisabledAuxButtons(snapshot)
            }

            AppControlState.READY -> {
                styleHeroTone(UiTone.COBALT, "已就绪 · 可直接启动")
                heroTitle.text = "原生直触增强已就绪"
                val dispInfo = snapshot.primaryDisplayLabel ?: "单块 DeX 外屏"
                heroSubtitle.text = "目标显示器：$dispInfo\n确认开启后本窗口将自动退到后台，可从通知栏随时恢复。"
                configurePrimaryButton(heroPrimaryButton, "开启原生直触增强", onEnableDirect)
                heroSecondaryButton.visibility = View.VISIBLE
                configureTonalButton(
                    heroSecondaryButton,
                    "开启外屏触控板（整屏光标模式）",
                    UiColors.BG_SURFACE_TONAL,
                    UiColors.STROKE_STRONG,
                    UiColors.TEXT_PRIMARY,
                    onEnableTouchpad
                )
            }
        }
    }

    private fun bindDisabledAuxButtons(snapshot: UiSnapshot) {
        val ready = snapshot.controlState == AppControlState.READY
        heroAuxDirectButton.isEnabled = ready
        heroAuxTouchpadButton.isEnabled = ready
        heroAuxDirectButton.setTextColor(if (ready) UiColors.TEXT_PRIMARY else UiColors.TEXT_DISABLED)
        heroAuxTouchpadButton.setTextColor(if (ready) UiColors.TEXT_PRIMARY else UiColors.TEXT_DISABLED)
        heroAuxDirectButton.setOnClickListener { onEnableDirect() }
        heroAuxTouchpadButton.setOnClickListener { onEnableTouchpad() }
    }

    private fun styleHeroTone(tone: UiTone, pillText: String) {
        val (heroStart, stroke, pillBg, pillStroke, dotColor, pillFg) = when (tone) {
            UiTone.EMERALD -> HeroPalette(
                UiColors.HERO_EMERALD_START, UiColors.STROKE_EMERALD,
                UiColors.STATE_DIRECT_SOFT, UiColors.STROKE_EMERALD,
                UiColors.STATE_DIRECT, UiColors.STATE_DIRECT_TEXT
            )
            UiTone.CYAN -> HeroPalette(
                UiColors.HERO_CYAN_START, UiColors.STROKE_CYAN,
                UiColors.STATE_TOUCHPAD_SOFT, UiColors.STROKE_CYAN,
                UiColors.STATE_TOUCHPAD, UiColors.STATE_TOUCHPAD_TEXT
            )
            UiTone.AMBER -> HeroPalette(
                UiColors.HERO_AMBER_START, UiColors.STROKE_AMBER,
                UiColors.STATE_WARNING_SOFT, UiColors.STROKE_AMBER,
                UiColors.STATE_WARNING, UiColors.STATE_WARNING_TEXT
            )
            UiTone.CORAL -> HeroPalette(
                UiColors.HERO_CORAL_START, UiColors.STROKE_CORAL,
                UiColors.STATE_DANGER_SOFT, UiColors.STROKE_CORAL,
                UiColors.STATE_DANGER, UiColors.STATE_DANGER_TEXT
            )
            else -> HeroPalette(
                UiColors.HERO_COBALT_START, UiColors.STROKE_COBALT,
                UiColors.ACCENT_COBALT_SOFT, UiColors.STROKE_COBALT,
                UiColors.ACCENT_COBALT, UiColors.ACCENT_COBALT_TEXT
            )
        }
        heroCard.background = UiDrawables.heroGradient(activity, heroStart, stroke, 20f)
        heroStatusRow.background = UiDrawables.pill(activity, pillBg, pillStroke)
        heroStatusDot.background = UiDrawables.dot(activity, dotColor)
        heroStatusPill.text = pillText
        heroStatusPill.setTextColor(pillFg)
    }

    private fun renderTelemetry(snapshot: UiSnapshot) {
        // Shizuku telemetry card
        val shizukuDotColor = when {
            snapshot.shizukuConnected -> UiColors.STATE_DIRECT
            snapshot.controlState == AppControlState.SHIZUKU_CONNECTING -> UiColors.STATE_WARNING
            else -> UiColors.STATE_DANGER
        }
        shizukuDot.background = UiDrawables.dot(activity, shizukuDotColor)
        shizukuCard.background = UiDrawables.card(
            activity,
            UiColors.BG_SURFACE,
            if (snapshot.shizukuConnected) UiColors.STROKE_SUBTLE else UiColors.STROKE_CORAL,
            16f
        )
        shizukuValue.text = if (snapshot.shizukuConnected) "已连接" else "未连接"
        shizukuValue.setTextColor(if (snapshot.shizukuConnected) UiColors.TEXT_PRIMARY else UiColors.STATE_DANGER_TEXT)
        shizukuMeta.text = snapshot.shizukuStatusText

        // External display telemetry card
        val ext = snapshot.externalDisplays
        val extOk = ext.size == 1
        val extDotColor = when {
            snapshot.controlState == AppControlState.TOUCHPAD_ACTIVE -> UiColors.STATE_TOUCHPAD
            extOk -> UiColors.STATE_DIRECT
            else -> UiColors.STATE_WARNING
        }
        displayDot.background = UiDrawables.dot(activity, extDotColor)
        displayCard.background = UiDrawables.card(
            activity,
            UiColors.BG_SURFACE,
            if (extOk) UiColors.STROKE_SUBTLE else UiColors.STROKE_AMBER,
            16f
        )
        when (ext.size) {
            0 -> {
                displayValue.text = "未检测到外屏"
                displayValue.setTextColor(UiColors.STATE_WARNING_TEXT)
                displayMeta.text = "要求恰好 1 块 DeX 外屏"
            }
            1 -> {
                val d = ext.single()
                displayValue.text = "ID ${d.displayId} · ${d.name}"
                displayValue.setTextColor(UiColors.TEXT_PRIMARY)
                displayMeta.text = "${d.mode.physicalWidth}×${d.mode.physicalHeight} · 单屏可用"
            }
            else -> {
                displayValue.text = "已连接 ${ext.size} 块外屏"
                displayValue.setTextColor(UiColors.STATE_WARNING_TEXT)
                displayMeta.text = "请仅保留 1 块外屏"
            }
        }
    }

    private fun renderGesturePreview() {
        gestureCardTitle.text = if (isTwoPane) "手势对照表（双模式）" else "常用手势速览"

        // Update segmented tabs
        if (gestureTabDirect) {
            gestureTabDirectBtn.background = UiDrawables.card(activity, UiColors.STATE_DIRECT_SOFT, UiColors.STROKE_EMERALD, 9f)
            gestureTabDirectBtn.setTextColor(UiColors.STATE_DIRECT_TEXT)
            gestureTabPadBtn.background = null
            gestureTabPadBtn.setTextColor(UiColors.TEXT_MUTED)
        } else {
            gestureTabPadBtn.background = UiDrawables.card(activity, UiColors.STATE_TOUCHPAD_SOFT, UiColors.STROKE_CYAN, 9f)
            gestureTabPadBtn.setTextColor(UiColors.STATE_TOUCHPAD_TEXT)
            gestureTabDirectBtn.background = null
            gestureTabDirectBtn.setTextColor(UiColors.TEXT_MUTED)
        }

        val rows = when {
            isTwoPane && gestureTabDirect -> GestureCatalog.directTouch
            isTwoPane && !gestureTabDirect -> GestureCatalog.touchpad
            gestureTabDirect -> GestureCatalog.directQuickPreview
            else -> GestureCatalog.touchpadQuickPreview
        }
        gestureRowsContainer.removeAllViews()
        rows.forEachIndexed { idx, spec ->
            val row = buildGestureRow(spec, gestureTabDirect)
            gestureRowsContainer.addView(row, lpMatchWrap(bottom = if (idx == rows.lastIndex) 0 else 6))
        }
    }

    fun showGestureDialog(initialDirect: Boolean = gestureTabDirect) {
        var showingDirect = initialDirect
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiDrawables.card(activity, UiColors.BG_DIALOG, UiColors.STROKE_STRONG, 22f)
            setPadding(activity.dp(18), activity.dp(18), activity.dp(18), activity.dp(16))
        }

        val titleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(activity).apply {
                text = "外屏和触控区手势"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(UiColors.TEXT_PRIMARY)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(activity).apply {
                text = "按模式分组"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(UiColors.ACCENT_COBALT_TEXT)
            })
        }
        container.addView(titleRow, lpMatchWrap(bottom = 12))

        val listHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val noteView = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(UiColors.TEXT_DIM)
            setLineSpacing(activity.dpf(2f), 1f)
        }

        lateinit var tabDirect: TextView
        lateinit var tabPad: TextView

        fun populate() {
            if (showingDirect) {
                tabDirect.background = UiDrawables.card(activity, UiColors.STATE_DIRECT_SOFT, UiColors.STROKE_EMERALD, 9f)
                tabDirect.setTextColor(UiColors.STATE_DIRECT_TEXT)
                tabPad.background = null
                tabPad.setTextColor(UiColors.TEXT_MUTED)
                noteView.text = "三指左滑会关闭外屏所有普通应用窗口，未保存内容可能丢失。三指右滑请求系统息屏，手机也可能锁屏。"
            } else {
                tabPad.background = UiDrawables.card(activity, UiColors.STATE_TOUCHPAD_SOFT, UiColors.STROKE_CYAN, 9f)
                tabPad.setTextColor(UiColors.STATE_TOUCHPAD_TEXT)
                tabDirect.background = null
                tabDirect.setTextColor(UiColors.TEXT_MUTED)
                noteView.text = "注：外屏触控板模式会暂停外屏手指直触；手机触控区与外屏整屏手势是两个独立入口，缩放和前进需应用支持快捷键。"
            }
            listHost.removeAllViews()
            val list = if (showingDirect) GestureCatalog.directTouch else GestureCatalog.touchpad
            list.forEachIndexed { idx, item ->
                listHost.addView(buildGestureRow(item, showingDirect), lpMatchWrap(bottom = if (idx == list.lastIndex) 0 else 6))
            }
        }

        tabDirect = buildSegTab("原生直触增强") { showingDirect = true; populate() }
        tabPad = buildSegTab("触控板模式") { showingDirect = false; populate() }
        val segRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiDrawables.card(activity, UiColors.BG_TERMINAL, UiColors.STROKE_SUBTLE, 12f)
            setPadding(activity.dp(3), activity.dp(3), activity.dp(3), activity.dp(3))
            addView(tabDirect, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(4) })
            addView(tabPad, LinearLayout.LayoutParams(0, -2, 1f))
        }
        container.addView(segRow, lpMatchWrap(bottom = 12))

        val scroller = ScrollView(activity).apply {
            addView(listHost, ViewGroup.LayoutParams(-1, -2))
        }
        container.addView(scroller, LinearLayout.LayoutParams(-1, -2, 1f))
        container.addView(noteView, lpMatchWrap(top = 10, bottom = 12))

        var dialog: AlertDialog? = null
        val closeBtn = styledButton("知道了", primary = true).apply {
            setOnClickListener { dialog?.dismiss() }
        }
        container.addView(closeBtn, lpMatchWrap())

        populate()
        dialog = AlertDialog.Builder(activity)
            .setView(container)
            .create().apply {
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                show()
            }
    }

    fun showEnableConfirmDialog(direct: Boolean, onConfirm: () -> Unit) {
        val accentStroke = if (direct) UiColors.STROKE_EMERALD else UiColors.STROKE_AMBER
        val pillBg = if (direct) UiColors.STATE_DIRECT_SOFT else UiColors.STATE_TOUCHPAD_SOFT
        val pillFg = if (direct) UiColors.STATE_DIRECT_TEXT else UiColors.STATE_TOUCHPAD_TEXT

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiDrawables.card(activity, UiColors.BG_DIALOG, accentStroke, 22f)
            setPadding(activity.dp(18), activity.dp(18), activity.dp(18), activity.dp(16))
        }

        container.addView(TextView(activity).apply {
            text = if (direct) "原生直触增强 · 确认开启" else "外屏触控板 · 确认切换"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(pillFg)
            background = UiDrawables.pill(activity, pillBg)
            setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(4))
        }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = activity.dp(10) })

        container.addView(TextView(activity).apply {
            text = if (direct) "开启原生直触增强？" else "将 Wacom 外屏切为触控板？"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
        }, lpMatchWrap(bottom = 8))

        if (!direct) {
            container.addView(TextView(activity).apply {
                text = "重要提示：切换后外屏手指直触将暂停，请先将手指移开外屏。随时可从通知栏或本页恢复。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(UiColors.STATE_WARNING_TEXT)
                setLineSpacing(activity.dpf(2f), 1f)
                background = UiDrawables.card(activity, UiColors.STATE_WARNING_SOFT, UiColors.STROKE_AMBER, 12f)
                setPadding(activity.dp(12), activity.dp(9), activity.dp(12), activity.dp(9))
            }, lpMatchWrap(bottom = 10))
        }

        container.addView(TextView(activity).apply {
            text = if (direct) {
                "双指轻点返回，静止按住 0.5 秒松开右键。双指左滑最小化，右滑关闭当前窗口。三指左滑关闭外屏所有应用，请先保存内容。三指右滑息屏，可能同时锁定手机。"
            } else {
                "手指滑动控制光标，轻点左键，双指轻点右键，双指静止按住 0.75 秒松开恢复默认缩放。"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(UiColors.TEXT_SECONDARY)
            setLineSpacing(activity.dpf(3f), 1f)
        }, lpMatchWrap(bottom = 10))

        container.addView(TextView(activity).apply {
            text = "确认后服务将在后台启动，控制窗口会自动退到后台，无需常驻悬浮遮挡桌面。"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(UiColors.TEXT_MUTED)
            background = UiDrawables.card(activity, UiColors.BG_TERMINAL, UiColors.STROKE_SUBTLE, 10f)
            setPadding(activity.dp(10), activity.dp(8), activity.dp(10), activity.dp(8))
        }, lpMatchWrap(bottom = 14))

        var dialog: AlertDialog? = null
        val cancelBtn = styledButton("取消", primary = false).apply {
            setOnClickListener { dialog?.dismiss() }
        }
        val confirmBtn = styledButton(if (direct) "开启" else "确认切换", primary = true).apply {
            setOnClickListener {
                dialog?.dismiss()
                onConfirm()
            }
        }
        container.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(cancelBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(10) })
            addView(confirmBtn, LinearLayout.LayoutParams(0, -2, 1f))
        }, lpMatchWrap())

        dialog = AlertDialog.Builder(activity)
            .setView(ScrollView(activity).apply { addView(container) })
            .create().apply {
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                show()
            }
    }

    private fun buildTopBar(): LinearLayout {
        val iconFrame = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            background = UiDrawables.card(activity, 0xFF172542.toInt(), UiColors.STROKE_COBALT, 10f)
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, LinearLayout.LayoutParams(activity.dp(24), activity.dp(24)))
        }
        val titleText = TextView(activity).apply {
            text = activity.getString(R.string.app_name)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val versionPill = TextView(activity).apply {
            setSingleLine()
            ellipsize = TextUtils.TruncateAt.END
            text = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName?.substringBefore("-")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_MUTED)
            background = UiDrawables.pill(activity, UiColors.BG_SURFACE_ELEVATED, UiColors.STROKE_SUBTLE)
            setPadding(activity.dp(7), activity.dp(2), activity.dp(7), activity.dp(2))
        }
        val gestureBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dp(48)
            background = UiDrawables.tonalButton(activity, UiColors.BG_SURFACE_ELEVATED, UiColors.STROKE_STRONG, 999f)
            setPadding(activity.dp(12), activity.dp(8), activity.dp(14), activity.dp(8))
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_gesture_guide)
            }, LinearLayout.LayoutParams(activity.dp(16), activity.dp(16)).apply { marginEnd = activity.dp(6) })
            addView(TextView(activity).apply {
                text = "手势说明"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(UiColors.TEXT_PRIMARY)
            })
            setOnClickListener { showGestureDialog(gestureTabDirect) }
        }

        val leftBrand = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(iconFrame, LinearLayout.LayoutParams(activity.dp(32), activity.dp(32)).apply { marginEnd = activity.dp(9) })
            addView(titleText, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = activity.dp(7) })
            addView(versionPill, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = activity.dp(8) })
            addView(headerStatusBadge)
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dp(48)
            addView(leftBrand, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
            addView(gestureBtn)
        }
    }

    private fun buildTelemetryCard(
        label: String,
        dotView: View,
        valueView: TextView,
        metaView: TextView,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        minimumHeight = activity.dp(78)
        background = UiDrawables.card(activity, UiColors.BG_SURFACE, UiColors.STROKE_SUBTLE, 16f)
        setPadding(activity.dp(12), activity.dp(11), activity.dp(12), activity.dp(11))
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(activity).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(UiColors.TEXT_MUTED)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(dotView, LinearLayout.LayoutParams(activity.dp(8), activity.dp(8)))
        }, lpMatchWrap(bottom = 5))
        addView(valueView, lpMatchWrap(bottom = 2))
        addView(metaView, lpMatchWrap())
        setOnClickListener { onClick() }
    }

    private fun buildGestureRow(spec: GestureRowSpec, directMode: Boolean): LinearLayout {
        val bg = if (spec.danger) UiColors.STATE_DANGER_SOFT else UiColors.BG_SURFACE_ELEVATED
        val stroke = if (spec.danger) UiColors.STROKE_CORAL else UiColors.STROKE_SUBTLE
        val badgeBg = when {
            spec.danger -> UiColors.STATE_DANGER_BADGE
            directMode && (spec.fingers == "1指" || spec.fingers == "2指") -> UiColors.STATE_DIRECT_SOFT
            !directMode && (spec.fingers == "1指" || spec.fingers == "2指") -> UiColors.STATE_TOUCHPAD_SOFT
            else -> UiColors.ACCENT_COBALT_SOFT
        }
        val badgeFg = when {
            spec.danger -> UiColors.STATE_DANGER_TEXT
            directMode && (spec.fingers == "1指" || spec.fingers == "2指") -> UiColors.STATE_DIRECT_TEXT
            !directMode && (spec.fingers == "1指" || spec.fingers == "2指") -> UiColors.STATE_TOUCHPAD_TEXT
            else -> UiColors.ACCENT_COBALT_TEXT
        }

        val badge = TextView(activity).apply {
            text = spec.fingers
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(badgeFg)
            background = UiDrawables.pill(activity, badgeBg)
            setPadding(activity.dp(7), activity.dp(2), activity.dp(7), activity.dp(2))
        }
        val actionView = TextView(activity).apply {
            text = spec.action
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(UiColors.TEXT_PRIMARY)
        }
        val resultView = TextView(activity).apply {
            text = spec.result
            gravity = Gravity.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(if (spec.danger) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            setTextColor(if (spec.danger) UiColors.STATE_DANGER_TEXT else UiColors.TEXT_MUTED)
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiDrawables.card(activity, bg, stroke, 11f)
            setPadding(activity.dp(10), activity.dp(8), activity.dp(10), activity.dp(8))
            addView(badge, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = activity.dp(7) })
            addView(actionView, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = activity.dp(8) })
            addView(resultView, LinearLayout.LayoutParams(0, -2, 1.05f))
        }
    }

    private fun buildSegTab(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER
        minimumHeight = activity.dp(48)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(activity.dp(8), activity.dp(7), activity.dp(8), activity.dp(7))
        setOnClickListener { onClick() }
    }

    private fun buildSmallActionChip(label: String, iconRes: Int, textColor: Int, onClick: () -> Unit): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dp(48)
            background = UiDrawables.tonalButton(activity, UiColors.BG_SURFACE_TONAL, UiColors.STROKE_STRONG, 10f)
            setPadding(activity.dp(10), activity.dp(6), activity.dp(10), activity.dp(6))
            addView(ImageView(activity).apply {
                setImageResource(iconRes)
            }, LinearLayout.LayoutParams(activity.dp(14), activity.dp(14)).apply { marginEnd = activity.dp(5) })
            addView(TextView(activity).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(textColor)
            })
            setOnClickListener { onClick() }
        }

    private fun styledButton(label: String, primary: Boolean): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        minimumHeight = activity.dp(if (primary) 52 else 48)
        minimumHeight = minHeight
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (primary) 15f else 13.5f)
        setTypeface(Typeface.DEFAULT_BOLD)
        setTextColor(UiColors.TEXT_PRIMARY)
        setPadding(activity.dp(14), activity.dp(10), activity.dp(14), activity.dp(10))
        stateListAnimator = null
        elevation = 0f
        background = if (primary) UiDrawables.primaryButton(activity) else UiDrawables.tonalButton(activity)
    }

    private fun configurePrimaryButton(button: Button, label: String, action: () -> Unit) {
        button.isEnabled = true
        button.text = label
        button.setTextColor(UiColors.TEXT_PRIMARY)
        button.background = UiDrawables.primaryButton(activity, UiColors.ACCENT_COBALT, UiColors.ACCENT_COBALT_DARK)
        button.setOnClickListener { action() }
    }

    private fun configureDangerButton(button: Button, label: String, action: () -> Unit) {
        button.isEnabled = true
        button.text = label
        button.setTextColor(UiColors.TEXT_PRIMARY)
        button.background = UiDrawables.primaryButton(activity, UiColors.STATE_DANGER, UiColors.STATE_DANGER_DARK)
        button.setOnClickListener { action() }
    }

    private fun configureTonalButton(
        button: Button,
        label: String,
        fill: Int,
        stroke: Int,
        textColor: Int,
        action: () -> Unit
    ) {
        button.isEnabled = true
        button.text = label
        button.setTextColor(textColor)
        button.background = UiDrawables.tonalButton(activity, fill, stroke)
        button.setOnClickListener { action() }
    }

    private fun lpMatchWrap(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = activity.dp(top)
            bottomMargin = activity.dp(bottom)
        }

    private data class HeroPalette(
        val heroStart: Int,
        val stroke: Int,
        val pillBg: Int,
        val pillStroke: Int,
        val dotColor: Int,
        val pillFg: Int
    )
}
