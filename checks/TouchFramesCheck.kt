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
    check(actions == listOf(TouchAction.LEFT_CLICK, TouchAction.RIGHT_CLICK, TouchAction.BACK, TouchAction.ALL_APPS))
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
    liftAt(860)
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
    check(runCatching { frames.event(0, 3, 0, 99) }.isFailure)
    println("Type B contact, staggered lift, motion and lost frame checks passed")
}
