package com.shiyin.music.perf

/** 测试用纯计数器（不读 Compose 状态，不会反过来影响被测量的重组）。 */
object PerfCount {
    @Volatile var hostComps = 0
    @Volatile var albumDetailComps = 0
}
