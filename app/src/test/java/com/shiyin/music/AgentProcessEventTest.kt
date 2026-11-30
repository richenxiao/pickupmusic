package com.shiyin.music

import org.junit.Assert.assertEquals
import org.junit.Test

/** 过程事件必须按真实调用编号收尾，不能把类型当编号而永久 RUNNING。 */
class AgentProcessEventTest {
    @Test
    fun `完成事件更新同一调用并保留真实耗时`() {
        val events = listOf(
            MainViewModel.ProcessStep(id = "web:1", type = "web", label = "联网搜索", status = "RUNNING"),
            MainViewModel.ProcessStep(id = "web:2", type = "web", label = "再次搜索", status = "RUNNING"),
        )
        val out = finishAgentProcessEvent(
            events, id = "web:1", status = "DONE", startedAtMs = 1_000, nowMs = 2_842,
            detail = "找到来源",
        )
        assertEquals("DONE", out[0].status)
        assertEquals(1_842L, out[0].durationMs)
        assertEquals("找到来源", out[0].detail)
        assertEquals("RUNNING", out[1].status)
    }

    @Test
    fun `回合封存前所有遗留运行项都进入终态并结算耗时`() {
        val events = listOf(
            MainViewModel.ProcessStep(id = "intent", type = "thinking", label = "正在思考", status = "RUNNING"),
            MainViewModel.ProcessStep(id = "web:1", type = "web", label = "联网搜索", status = "DONE", durationMs = 842),
        )
        val starts = mapOf("intent" to 1_000L, "web:1" to 2_000L)
        val out = finalizeAgentProcessEvents(events, starts, success = true, nowMs = 8_420)
        assertEquals("DONE", out[0].status)
        assertEquals("已思考", out[0].label)
        assertEquals(7_420L, out[0].durationMs)
        assertEquals(842L, out[1].durationMs)
    }

    @Test
    fun `失败回合不会把遗留运行项写成成功`() {
        val events = listOf(MainViewModel.ProcessStep(id = "web:1", type = "web", label = "搜索", status = "RUNNING"))
        val out = finalizeAgentProcessEvents(events, mapOf("web:1" to 100L), success = false, nowMs = 900)
        assertEquals("FAILED", out.single().status)
        assertEquals(800L, out.single().durationMs)
    }

    @Test
    fun `同一轮联网事件只保留一个过程块并过渡标题`() {
        val first = beginOrReuseAgentWebEvent(emptyList(), "联网搜索：AAA", nowMs = 1_000)
        val second = beginOrReuseAgentWebEvent(first, "联网搜索：BBB", nowMs = 2_000)
        assertEquals(1, second.size)
        assertEquals("联网搜索：BBB", second.single().label)
        assertEquals("RUNNING", second.single().status)
        assertEquals(1_000L, second.single().startedAtMs)
    }

    @Test
    fun `手动停止把正在思考改成已停止并结算耗时`() {
        val events = listOf(
            MainViewModel.ProcessStep(
                id = "intent", type = "thinking", label = "正在思考", status = "RUNNING", startedAtMs = 1_000,
            ),
            MainViewModel.ProcessStep(
                id = "web:1", type = "web", label = "联网搜索", status = "DONE", durationMs = 800,
            ),
        )
        val out = stopAgentProcessEvents(events, nowMs = 4_200)
        assertEquals("已停止思考", out[0].label)
        assertEquals("FAILED", out[0].status)
        assertEquals(3_200L, out[0].durationMs)
        assertEquals("DONE", out[1].status)
        assertEquals(800L, out[1].durationMs)
    }
}
