package com.tohyas.deskpad

fun main() {
    data class Motion(val type: TouchMotion, val x: Float, val y: Float)
    val actions = mutableListOf<TouchAction>()
    val moves = mutableListOf<Motion>()
    val gestures = TouchpadGestures(8f, 48f, 500L, { type, x, y -> moves.add(Motion(type, x, y)) }, { actions.add(it) })
    val first = TouchPoint(1, 0f, 0f)
    val base = listOf(first, TouchPoint(2, 40f, 0f), TouchPoint(3, 80f, 0f), TouchPoint(4, 120f, 0f))

    fun begin(count: Int) {
        gestures.begin(base.take(1), 0, false)
        for (size in 2..count) gestures.fingersChanged(base.take(size), 10)
    }

    fun lift(count: Int) {
        for (size in count - 1 downTo 1) gestures.fingersChanged(base.take(size), 70)
        gestures.finish(base.take(1), 80)
    }

    val taps = listOf(TouchAction.LEFT_CLICK, TouchAction.RIGHT_CLICK, TouchAction.BACK, TouchAction.ALL_APPS)
    for ((index, expected) in taps.withIndex()) {
        actions.clear()
        begin(index + 1)
        lift(index + 1)
        check(actions == listOf(expected)) { "Tap ${index + 1}: $actions" }
    }
    check(moves.isEmpty())

    actions.clear()
    begin(1)
    gestures.longPress()
    gestures.finish(base.take(1), 550)
    check(actions == listOf(TouchAction.LEFT_DOWN, TouchAction.FINISH_HOLD))

    actions.clear()
    begin(1)
    gestures.longPress()
    val dragged = listOf(first.copy(x = 20f, y = 35f))
    gestures.moved(dragged)
    gestures.finish(dragged, 650)
    check(actions == listOf(TouchAction.LEFT_DOWN, TouchAction.LEFT_UP))
    check(moves.single() == Motion(TouchMotion.POINTER, 20f, 35f))

    actions.clear()
    moves.clear()
    begin(2)
    gestures.moved(base.take(2).map { it.copy(x = it.x + 12, y = it.y + 25) })
    lift(2)
    check(moves.single() == Motion(TouchMotion.SCROLL, 12f, 25f))
    check(actions.isEmpty())

    moves.clear()
    begin(2)
    gestures.moved(listOf(first.copy(x = -15f), base[1].copy(x = 55f)))
    gestures.moved(listOf(first.copy(x = 1f), base[1].copy(x = 39f)))
    lift(2)
    check(moves == listOf(Motion(TouchMotion.ZOOM, 30f, 0f), Motion(TouchMotion.ZOOM, -32f, 0f)))
    check(actions.isEmpty())

    val swipes = listOf(
        Triple(0f, -60f, TouchAction.RECENTS), Triple(0f, 65f, TouchAction.HOME),
        Triple(-70f, 4f, TouchAction.PREVIOUS_APP), Triple(60f, 5f, TouchAction.NEXT_APP)
    )
    for ((dx, dy, expected) in swipes) {
        actions.clear()
        begin(3)
        val moved = base.take(3).map { it.copy(x = it.x + dx, y = it.y + dy) }
        gestures.moved(moved)
        gestures.moved(moved.map { it.copy(x = it.x + dx, y = it.y + dy) })
        lift(3)
        check(actions == listOf(expected)) { "$expected: $actions" }
    }

    actions.clear()
    begin(2)
    gestures.moved(listOf(first.copy(x = 20f, y = -20f), base[1].copy(x = 20f, y = 20f)))
    lift(2)
    check(actions.isEmpty()) { "Rotating fingers must not right-click" }

    begin(1)
    gestures.longPress()
    gestures.cancel()
    check(actions == listOf(TouchAction.LEFT_DOWN, TouchAction.LEFT_UP))

    actions.clear()
    moves.clear()
    gestures.begin(base.take(1), 0, true)
    gestures.moved(listOf(first.copy(x = 2f, y = -3f)))
    gestures.finish(listOf(first.copy(x = 2f, y = -3f)), 80)
    check(actions.isEmpty())
    check(moves.single() == Motion(TouchMotion.POINTER, 2f, -3f))

    for ((dx, dy, expected) in listOf(
        Triple(65f, 0f, TouchAction.BACK), Triple(-65f, 0f, TouchAction.FORWARD),
        Triple(0f, -65f, TouchAction.ZOOM_IN), Triple(0f, 65f, TouchAction.ZOOM_OUT)
    )) {
        actions.clear()
        begin(4)
        val moved = base.map { it.copy(x = it.x + dx, y = it.y + dy) }
        repeat(3) { gestures.moved(moved) }
        lift(4)
        check(actions == listOf(expected))
    }
    actions.clear()
    begin(4)
    gestures.moved(base.map { it.copy(x = it.x + 68, y = 65f) })
    lift(4)
    check(actions.isEmpty())
    begin(2)
    gestures.fingersChanged(base.take(1), 800)
    gestures.finish(base.take(1), 820)
    check(actions == listOf(TouchAction.RESET_ZOOM))
    actions.clear()
    begin(2)
    gestures.fingersChanged(base.take(1), 100)
    gestures.finish(base.take(1), 850)
    check(actions.isEmpty())
    moves.clear()
    begin(2)
    gestures.moved(listOf(first, base[1].copy(x = 90f)))
    lift(2)
    check(moves.single().type == TouchMotion.ZOOM)
    println("TouchpadGestures: taps, holds, drag, scrolling, pinch, reset, three/four finger swipes and cancellation passed")
}
