package com.tohyas.deskpad

// Linux multitouch type B. Values persist per slot between SYN_REPORT frames.
internal class TouchFrames(
    private val axes: IntArray,
    private val gestures: TouchpadGestures
) {
    private val ids = IntArray(32) { -1 }
    private val x = FloatArray(32)
    private val y = FloatArray(32)
    private var slot = axes[4]
    private var previous = emptyList<TouchPoint>()
    val empty get() = previous.isEmpty()

    fun event(type: Int, code: Int, value: Int, now: Long) {
        if (type == 3) {
            when (code) {
                0x2f -> slot = value.also { require(it in ids.indices) }
                0x39 -> ids[slot] = value
                0x35 -> x[slot] = (value - axes[0]) * 1920f / (axes[1] - axes[0])
                0x36 -> y[slot] = (value - axes[2]) * 1200f / (axes[3] - axes[2])
            }
            return
        }
        if (type != 0) return
        check(code != 3) { "外屏触摸帧丢失" }
        if (code != 0) return
        val points = buildList {
            for (i in ids.indices) if (ids[i] >= 0) add(TouchPoint(ids[i], x[i], y[i]))
        }
        val shared = points.count { point -> previous.any { it.id == point.id } }
        when {
            points.isEmpty() -> if (!empty) gestures.finish(previous, now)
            points.size > 4 -> gestures.cancel()
            empty -> gestures.begin(points, now, false)
            shared < minOf(previous.size, points.size) -> gestures.cancel()
            previous.size != points.size -> gestures.fingersChanged(points, now)
            else -> gestures.moved(points)
        }
        previous = points
    }
}
