package com.shiyin.music.ui

/**
 * 逐帧诊断日志开关（§11.10）。
 *
 * 转场验收用的 FlyDebug/TextFlyer 日志在验收期间打开、发布包默认关闭；
 * 用常量而不是 BuildConfig，release/debug 行为一致且不会被误开。
 */
internal object Diag {
    const val Enabled = false

    fun d(tag: String, msg: String) {
        if (Enabled) android.util.Log.d(tag, msg)
    }
}
