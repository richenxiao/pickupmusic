package com.shiyin.music.data.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * SSE 停滞看门狗([LlmClient.StreamStallWatchdog])的回归测试。
 *
 * 真机事故(2026-11-23,模拟器实测):sensenova 流式响应在思考链全部流出后,
 * 模型该给的 tool_calls chunk 始终不到,连接里只剩周期性保活字节 —— OkHttp 的
 * readTimeout 只管"**完全没有字节**",保活行把读超时无限刷新,Agent 页停在
 * 「思考中(用时 3550 秒)」整整一小时。看门狗盯的是**有意义数据**的到达时间,
 * 停滞超限就 cancel 整个请求,走既有的"网络异常→重试→报错"路径收口。
 */
class StreamStallWatchdogTest {

    @Test
    fun `停滞超过阈值触发 cancel`() {
        val fired = CountDownLatch(1)
        val wd = LlmClient.StreamStallWatchdog(stallMs = 60, tickMs = 5) { fired.countDown() }
        try {
            assertTrue("停滞 60ms 后看门狗必须触发", fired.await(2, TimeUnit.SECONDS))
            assertTrue(wd.stalled)
        } finally {
            wd.close()
        }
    }

    @Test
    fun `持续有有意义数据时不触发`() {
        val fired = CountDownLatch(1)
        val wd = LlmClient.StreamStallWatchdog(stallMs = 120, tickMs = 5) { fired.countDown() }
        try {
            // 每 20ms 喂一次有意义数据,横跨 300ms(远超 stallMs)也不许触发
            val deadline = System.nanoTime() + 300_000_000L
            while (System.nanoTime() < deadline) {
                wd.onMeaningful()
                Thread.sleep(20)
            }
            assertFalse("有持续数据流入不算停滞", wd.stalled)
            assertFalse(fired.await(50, TimeUnit.MILLISECONDS))
        } finally {
            wd.close()
        }
    }

    @Test
    fun `关闭后不再触发`() {
        val fired = CountDownLatch(1)
        val wd = LlmClient.StreamStallWatchdog(stallMs = 40, tickMs = 5) { fired.countDown() }
        wd.close()
        assertFalse("close 之后触发就是泄漏", fired.await(300, TimeUnit.MILLISECONDS))
        assertFalse(wd.stalled)
    }
}
