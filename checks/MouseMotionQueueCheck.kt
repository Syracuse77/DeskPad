package com.tohyas.deskpad

import java.util.concurrent.Executor

fun main() {
    val tasks = ArrayDeque<Runnable>()
    val executor = Executor { tasks.addLast(it) }
    val queue = MouseMotionQueue(executor)
    val writes = mutableListOf<String>()
    val write = { dx: Int, dy: Int -> writes.add("move $dx $dy"); Unit }

    queue.move(1, 1) { dx, dy ->
        write(dx, dy)
        // Emulate input arriving while the first Binder write is still in progress.
        repeat(240) { queue.move(1, -2, write) }
        check(tasks.size == 1)
    }
    tasks.removeFirst().run()
    queue.sealBatch()
    executor.execute { writes.add("right click") }
    queue.move(-4, 9, write)
    queue.move(3, -5, write)
    while (tasks.isNotEmpty()) tasks.removeFirst().run()
    check(writes == listOf("move 1 1", "move 240 -480", "right click", "move -1 4"))

    queue.move(5, -3, write)
    queue.move(-5, 3, write)
    check(tasks.size == 1)
    tasks.removeFirst().run()
    check(writes.size == 4)

    writes.clear()
    queue.move(7, 2, write)
    queue.sealBatch()
    executor.execute { writes.add("left down") }
    queue.move(20, 10, write)
    queue.move(30, 12, write)
    queue.sealBatch()
    executor.execute { writes.add("left up") }
    queue.move(1, 3, write)
    while (tasks.isNotEmpty()) tasks.removeFirst().run()
    check(writes == listOf("move 7 2", "left down", "move 50 22", "left up", "move 1 3"))

    println("MouseMotionQueue: displacement, coalescing, click and drag ordering passed")
}
