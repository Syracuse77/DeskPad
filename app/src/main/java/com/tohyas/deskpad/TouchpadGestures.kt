package com.tohyas.deskpad

import kotlin.math.abs
import kotlin.math.hypot

internal enum class TouchMotion { POINTER, SCROLL, ZOOM }

internal enum class TouchAction {
    LEFT_CLICK, RIGHT_CLICK, LEFT_DOWN, LEFT_UP, FINISH_HOLD,
    BACK, ALL_APPS, HOME, RECENTS, PREVIOUS_APP, NEXT_APP,
    FORWARD, ZOOM_IN, ZOOM_OUT, RESET_ZOOM, CLOSE_WINDOW, MINIMIZE_WINDOW, CLOSE_ALL, SLEEP
}

internal data class TouchPoint(val id: Int, val x: Float, val y: Float)

internal class TouchpadGestures(
    private val slop: Float,
    private val swipeDistance: Float,
    private val maxTapMs: Long,
    private val motion: (TouchMotion, Float, Float) -> Unit,
    private val action: (TouchAction) -> Unit,
    private val directRightAt: ((Float, Float) -> Unit)? = null
) {
    private enum class Mode { PENDING, MOVE, SCROLL, ZOOM, HOLD, DRAG, DONE }

    private var mode = Mode.DONE
    private var startedAt = 0L
    private var twoFingerStart = 0L
    private var holdCenter = Position(0f, 0f, 0f)
    private val direct = directRightAt != null
    private val holdMs = if (direct) 500L else 750L
    private var heldTwo = false
    private var pendingSwipe: TouchAction? = null
    private var fingers = 0
    private var peak = 0
    private var lifting = false
    private var tapAllowed = false
    private var origins = emptyList<TouchPoint>()
    private var reference = Position(0f, 0f, 0f)

    fun begin(points: List<TouchPoint>, time: Long, manualHold: Boolean) {
        mode = if (manualHold) Mode.MOVE else Mode.PENDING
        startedAt = time
        twoFingerStart = time
        heldTwo = false
        pendingSwipe = null
        peak = points.size
        lifting = false
        tapAllowed = !manualHold
        resetReference(points)
    }

    fun fingersChanged(points: List<TouchPoint>, time: Long) {
        if (points.size < fingers) {
            if (!lifting && fingers == 2 && peak == 2 && time - twoFingerStart >= holdMs) {
                heldTwo = true
            }
            lifting = true
        } else if (lifting || mode != Mode.PENDING || points.size > 4) {
            cancel()
        } else {
            peak = maxOf(peak, points.size)
            pendingSwipe = null
            if (points.size == 2) twoFingerStart = time
        }
        resetReference(points)
    }

    fun moved(points: List<TouchPoint>) {
        if (mode == Mode.DONE || points.size != fingers || points.isEmpty()) return
        if (mode == Mode.PENDING && movedPastSlop(points)) tapAllowed = false
        if (lifting) {
            return
        }

        val current = position(points)
        val dx = current.x - reference.x
        val dy = current.y - reference.y
        val span = current.span - reference.span
        val distance = hypot(dx, dy)
        if (direct && fingers in 2..3) {
            pendingSwipe = directSwipe(points, dx, dy, span)
            return
        }
        if (mode == Mode.PENDING) {
            when (fingers) {
                1 -> if (distance >= slop) mode = Mode.MOVE
                2 -> {
                    val spread = abs(span) / 2
                    val largest = maxOf(spread, distance)
                    val smallest = minOf(spread, distance)
                    if (largest >= slop && (largest >= 2 * slop || largest > 1.3f * smallest)) {
                        // One stationary finger gives equal span and centre displacement.
                        mode = if (spread >= distance * 0.95f) Mode.ZOOM else Mode.SCROLL
                    }
                }
                3 -> if (maxOf(abs(dx), abs(dy)) >= swipeDistance) {
                    action(if (abs(dx) > abs(dy)) {
                        if (dx < 0) TouchAction.PREVIOUS_APP else TouchAction.NEXT_APP
                    } else {
                        if (dy < 0) TouchAction.RECENTS else TouchAction.HOME
                    })
                    mode = Mode.DONE
                }
                4 -> {
                    val horizontal = abs(dx) > abs(dy)
                    val delta = if (horizontal) dx else dy
                    val cross = if (horizontal) dy else dx
                    if (abs(delta) < swipeDistance || abs(delta) < 1.4f * abs(cross)) return
                    val together = points.all { point ->
                        val origin = origins.firstOrNull { it.id == point.id } ?: return@all false
                        val travel = if (horizontal) point.x - origin.x else point.y - origin.y
                        travel * delta > 0 && abs(travel) >= swipeDistance / 2
                    }
                    if (!together) return
                    action(when {
                        horizontal && dx > 0 -> TouchAction.BACK
                        horizontal -> TouchAction.FORWARD
                        dy < 0 -> TouchAction.ZOOM_IN
                        else -> TouchAction.ZOOM_OUT
                    })
                    mode = Mode.DONE
                }
            }
        }

        when (mode) {
            Mode.MOVE, Mode.DRAG -> motion(TouchMotion.POINTER, dx, dy)
            Mode.SCROLL -> motion(TouchMotion.SCROLL, dx, dy)
            Mode.ZOOM -> motion(TouchMotion.ZOOM, span, 0f)
            Mode.HOLD -> {
                if (distance < slop) return
                mode = Mode.DRAG
                motion(TouchMotion.POINTER, dx, dy)
            }
            Mode.PENDING, Mode.DONE -> return
        }
        reference = current
    }

    private fun directSwipe(points: List<TouchPoint>, dx: Float, dy: Float, span: Float): TouchAction? {
        val horizontal = abs(dx) > abs(dy)
        val delta = if (horizontal) dx else dy
        val cross = if (horizontal) dy else dx
        if (abs(delta) < swipeDistance || abs(delta) < 1.5f * abs(cross)) return null
        if (fingers == 2 && abs(span) > abs(delta) * 0.5f) return null
        for (point in points) {
            val start = origins.firstOrNull { it.id == point.id } ?: return null
            val travel = if (horizontal) point.x - start.x else point.y - start.y
            if (travel * delta <= 0 || abs(travel) < swipeDistance / 2) return null
        }
        return when {
            fingers == 3 && !horizontal -> if (dy < 0) TouchAction.RECENTS else TouchAction.HOME
            fingers == 3 -> if (dx > 0) TouchAction.SLEEP else TouchAction.CLOSE_ALL
            horizontal -> if (dx < 0) TouchAction.MINIMIZE_WINDOW else TouchAction.CLOSE_WINDOW
            dy < 0 -> TouchAction.RECENTS
            else -> TouchAction.HOME
        }
    }

    fun longPress() {
        if (mode == Mode.PENDING && peak == 1 && !lifting && tapAllowed) {
            mode = Mode.HOLD
            action(TouchAction.LEFT_DOWN)
        }
    }

    fun finish(points: List<TouchPoint>, time: Long) {
        when (mode) {
            Mode.HOLD -> action(TouchAction.FINISH_HOLD)
            Mode.DRAG -> action(TouchAction.LEFT_UP)
            Mode.PENDING -> if (pendingSwipe != null) {
                action(requireNotNull(pendingSwipe))
            } else if (tapAllowed && !movedPastSlop(points)) {
                if (peak == 2 && (heldTwo || (!lifting && time - twoFingerStart >= holdMs))) {
                    if (directRightAt == null) {
                        action(TouchAction.RESET_ZOOM)
                    } else {
                        // Wacom 2256x1504 scanout, DeX content occupies rows 47..1456.
                        val y = (holdCenter.y * 1504f / 1200f - 47f) * 1200f / 1410f
                        if (y >= 0f && y < 1200f) directRightAt(holdCenter.x.coerceIn(0f, 1919f), y)
                    }
                } else if (time - startedAt <= maxTapMs) when (peak) {
                    1 -> action(TouchAction.LEFT_CLICK)
                    2 -> action(if (direct) TouchAction.BACK else TouchAction.RIGHT_CLICK)
                    3 -> action(if (direct) TouchAction.ALL_APPS else TouchAction.BACK)
                    4 -> action(TouchAction.ALL_APPS)
                }
            }
            else -> Unit
        }
        reset()
    }

    fun cancel() {
        if (mode == Mode.HOLD || mode == Mode.DRAG) action(TouchAction.LEFT_UP)
        reset()
    }

    fun reset() {
        mode = Mode.DONE
        peak = 0
        lifting = false
        resetReference(emptyList())
    }

    private fun movedPastSlop(points: List<TouchPoint>): Boolean = points.any { point ->
        val origin = origins.firstOrNull { it.id == point.id } ?: return@any true
        hypot(point.x - origin.x, point.y - origin.y) >= slop
    }

    private fun resetReference(points: List<TouchPoint>) {
        fingers = points.size
        origins = points
        reference = position(points)
        if (points.size == 2 && !lifting) holdCenter = reference
    }

    private fun position(points: List<TouchPoint>): Position {
        if (points.isEmpty()) return Position(0f, 0f, 0f)
        val span = if (points.size == 2) hypot(points[0].x - points[1].x, points[0].y - points[1].y) else 0f
        var x = 0f
        var y = 0f
        for (point in points) {
            x += point.x
            y += point.y
        }
        return Position(x / points.size, y / points.size, span)
    }

    private data class Position(val x: Float, val y: Float, val span: Float)
}
