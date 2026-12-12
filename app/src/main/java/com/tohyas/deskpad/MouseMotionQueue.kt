package com.tohyas.deskpad

import java.util.concurrent.Executor

// Uses the same serial executor as clicks and device lifecycle commands.
internal class MouseMotionQueue(private val executor: Executor) {
    private class Movement(var dx: Int, var dy: Int)

    private var pending: Movement? = null

    @Synchronized
    fun move(dx: Int, dy: Int, write: (Int, Int) -> Unit) {
        val current = pending
        if (current != null) {
            current.dx += dx
            current.dy += dy
            return
        }

        val movement = Movement(dx, dy)
        pending = movement
        executor.execute {
            synchronized(this) {
                if (pending === movement) pending = null
            }
            if (movement.dx != 0 || movement.dy != 0) write(movement.dx, movement.dy)
        }
    }

    // Later movement must be queued behind the next click or device command.
    @Synchronized
    fun sealBatch() {
        pending = null
    }
}
