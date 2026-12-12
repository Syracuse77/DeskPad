package com.tohyas.deskpad

fun main() {
    val actions = mutableListOf<TouchAction>()
    val moves = mutableListOf<TouchMotion>()
    val clicks = mutableListOf<Pair<Float, Float>>()
    val gestures = TouchpadGestures(5f, 48f, 450, { type, _, _ -> moves.add(type) }, actions::add,
        directRightAt = { x, y -> clicks.add(x to y) })
    val frames = TouchFrames(intArrayOf(0, 16383, 0, 9599, 0), gestures)
    fun abs(code: Int, value: Int) = frames.event(3, code, value, 0)
    fun sync() = frames.event(0, 0, 0, 60)
    fun contact(slot: Int, down: Boolean) {
        abs(47, slot)
        abs(57, if (down) slot + 12 else -1)
        if (down) {
            abs(53, 1000 + slot * 1200)
            abs(54, 3000)
        }
        sync()
    }
    for (count in 1..4) {
        for (i in 0 until count) contact(i, true)
        for (i in 0 until count) contact(i, false)
    }
    check(actions == listOf(TouchAction.LEFT_CLICK, TouchAction.BACK, TouchAction.ALL_APPS, TouchAction.ALL_APPS))
    contact(0, true)
    abs(53, 1400)
    sync()
    contact(0, false)
    check(moves == listOf(TouchMotion.POINTER) && actions.size == 4)
    check(clicks.isEmpty())
    fun liftAt(time: Long) {
        abs(57, -1)
        frames.event(0, 0, 0, time)
    }
    abs(57, 20)
    abs(53, 8192)
    abs(54, 4800)
    sync()
    liftAt(760)
    check(clicks.isEmpty()) { "Single-finger icon hold must not dismiss the native menu" }
    abs(57, 21)
    abs(53, 7192)
    sync()
    abs(47, 1)
    abs(57, 22)
    abs(53, 9192)
    abs(54, 4800)
    sync()
    liftAt(560)
    check(clicks.isEmpty())
    abs(47, 0)
    liftAt(900)
    check(clicks.single().first in 959f..961f && clicks.single().second in 599f..601f)
    contact(0, true)
    abs(53, 1800)
    sync()
    liftAt(900)
    contact(0, true)
    contact(1, true)
    contact(1, false)
    abs(47, 0)
    liftAt(900)
    check(clicks.size == 1)
    val base = List(4) { TouchPoint(it, it * 60f, 300f) }
    fun swipe(count: Int, dx: Float, dy: Float, expected: TouchAction?) {
        actions.clear()
        gestures.begin(base.take(count), 0, false)
        val moved = base.take(count).map { it.copy(x = it.x + dx, y = it.y + dy) }
        repeat(2) { gestures.moved(moved) }
        check(actions.isEmpty())
        gestures.fingersChanged(moved.take(1), 220)
        gestures.finish(moved.take(1), 260)
        check(actions == listOfNotNull(expected)) { "$count $dx $dy $actions" }
    }
    swipe(2, 0f, -70f, TouchAction.RECENTS)
    swipe(2, 0f, 70f, TouchAction.HOME)
    swipe(2, -70f, 0f, TouchAction.MINIMIZE_WINDOW)
    swipe(2, 70f, 0f, TouchAction.CLOSE_WINDOW)
    swipe(3, 70f, 0f, TouchAction.SLEEP)
    swipe(3, -70f, 0f, TouchAction.CLOSE_ALL)
    swipe(3, 0f, -70f, TouchAction.RECENTS)
    swipe(3, 0f, 70f, TouchAction.HOME)
    swipe(3, -30f, 0f, null)
    swipe(3, -70f, 65f, null)
    swipe(3, 70f, 65f, null)
    gestures.begin(base.take(2), 0, false)
    gestures.moved(listOf(base[0], base[1].copy(x = 200f)))
    gestures.finish(base.take(2), 650)
    gestures.begin(base.take(2), 0, false)
    gestures.finish(base.take(2), 499)
    check(actions.isEmpty() && clicks.size == 1)
    check(runCatching { frames.event(0, 3, 0, 99) }.isFailure)
    println("Type B contact, staggered lift, motion and lost frame checks passed")
}
