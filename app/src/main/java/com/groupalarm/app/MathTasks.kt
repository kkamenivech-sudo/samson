package com.groupalarm.app

/** 10 заготовленных простых примеров для «Точно проснуться». */
object MathTasks {
    data class Task(val question: String, val answer: Int)

    val all = listOf(
        Task("7 + 8", 15),
        Task("23 − 9", 14),
        Task("6 × 7", 42),
        Task("45 + 17", 62),
        Task("81 ÷ 9", 9),
        Task("12 × 4", 48),
        Task("64 − 28", 36),
        Task("9 + 16 + 5", 30),
        Task("15 × 3", 45),
        Task("100 − 37", 63),
    )

    /** Случайный пример, но не тот же самый, что был только что. */
    fun randomIndex(except: Int = -1): Int {
        val options = all.indices.filter { it != except }
        return options.random()
    }
}
