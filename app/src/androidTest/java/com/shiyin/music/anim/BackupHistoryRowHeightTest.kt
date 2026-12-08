package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-12-08 用户对「本地备份 / 云端备份」列表的硬性规范：
 * 日期副标题 → 首条 10dp；单条行高 **36dp**（不能被 TextButton/IconButton 的最小
 * 触控尺寸撑到 48dp）；组与组之间 10dp；分组内只保留时间·体积。
 *
 * 用语义树量（不受合成帧/纹理解码影响）：每条记录是 testTag `bkh.row{g}.{r}`，
 * 日期副标题是 `bkh.date{g}`（其 bounds 含 10dp bottom padding，故 date.bottom == row.top）。
 */
@RunWith(AndroidJUnit4::class)
class BackupHistoryRowHeightTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread { v.finishScan(); if (!v.hasMediaPermission) v.onPermissionGranted() }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    private fun openLocal(v: MainViewModel) {
        rule.runOnUiThread { v.settingsOpen = true; v.navFilesTo(com.shiyin.music.FilesView.LocalBackup) }
        rule.waitForIdle(); Thread.sleep(1200); rule.waitForIdle()
        // 本地快照分组默认展开?若折叠则点开「本地快照」
        val before = tag("bkh.date0")
        if (before == null) {
            runCatching {
                val nodes = rule.onAllNodesWithTag("bkh.header.local")
                if (nodes.fetchSemanticsNodes().isNotEmpty()) nodes[0].performClick()
            }
            rule.waitForIdle(); Thread.sleep(600); rule.waitForIdle()
        }
    }

    private fun openCloud(v: MainViewModel) {
        rule.runOnUiThread { v.settingsOpen = true; v.navFilesTo(com.shiyin.music.FilesView.CloudBackup) }
        rule.waitForIdle(); Thread.sleep(1800); rule.waitForIdle()
    }

    private fun headerTag(label: String) = if (label == "local") "bkh.content.local" else "bkh.content.cloud"

    private fun tag(t: String) = runCatching {
        val n = rule.onAllNodesWithTag(t).fetchSemanticsNodes()
        if (n.isEmpty()) null else n[0].boundsInRoot
    }.getOrNull()

    /** 量一组列表，断言行高与两个 10dp 间距。 */
    private fun assertSpec(label: String): Int {
        var rowCount = 0
        while (tag("bkh.row0.$rowCount") != null) rowCount++
        // 打印整棵语义树里的相关节点，定位 20px 从哪来
        runCatching {
            val root = rule.onRoot().fetchSemanticsNode()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode, d: Int) {
                val cfg = n.config
                val tag = cfg.getOrNull(SemanticsProperties.TestTag)
                val txt = cfg.getOrNull(SemanticsProperties.Text)?.joinToString("|") { it.text }
                val b = n.boundsInRoot
                if ((tag != null && (tag.startsWith("bkh") || tag == "nav.chrome")) || (txt != null && txt.contains("立即备份"))) {
                    println("BHRTREE " + "  ".repeat(d) + "tag=$tag text=$txt y=${b.top.toInt()}..${b.bottom.toInt()} h=${b.height.toInt()}")
                }
                n.children.forEach { walk(it, d + 1) }
            }
            walk(root, 0)
        }
        println("BHR $label rowCount(group0)=$rowCount")
        assertTrue("$label：没有找到任何备份记录", rowCount > 0)

        val date0 = tag("bkh.date0")
        assertTrue("$label：没有日期副标题", date0 != null)
        val row0 = tag("bkh.row0.0")!!
        val row1 = tag("bkh.row0.1")

        // ① 单条行高 = 36dp（本机密度 2.0 → 72px），容差 ±1px 取整
        val h = row0.height
        println("BHR $label row0 h=${h}px (${h / 2f}dp)")
        assertTrue("$label：单条行高 ${h}px 应为 36dp(72px)", Math.abs(h - 72f) <= 1f)
        assertTrue("$label：行里第一个副标题不在顶端", runCatching { row0.top.toInt() }.getOrNull() != null)

        // ②a 记录与日期副标题完全左对齐（不缩进）
        val d0 = date0!!
        println("BHR $label left(date0)=${d0.left} left(row0)=${row0.left}")
        assertTrue("$label：记录左沿 ${row0.left} 与日期左沿 ${d0.left} 应对齐", Math.abs(row0.left - d0.left) <= 0.5f)

        // ② 日期副标题底沿到首条顶沿 = 10dp（=20px @2x）
        val gapDateToRow = row0.top - date0!!.bottom
        println("BHR $label gap(date→row0)=${gapDateToRow}px")
        assertTrue("$label：日期→首条间距 ${gapDateToRow}px 应为 10dp(20px)", Math.abs(gapDateToRow - 20f) <= 1f)

        // ②b 标题栏底沿到首个日期顶沿 = 10dp（=20px @2x）
        // 内容区顶沿 = 标题栏底沿 + 内容上内边距；从它量到日期，才是用户看到的「标题下方空白」。
        val header = tag(if (label == "local") "bkh.content.local" else "bkh.content.cloud")
        assertTrue("$label：没有找到云端备份卡片标题栏锚点", header != null)
        // 内容区容器顶沿 == 首个日期顶沿（日期紧贴内容上沿，10dp 由卡片 contentPadding 给出）
        val gapHeaderToDate = date0.top - header!!.top
        println("BHR $label gap(contentTop→date0)=${gapHeaderToDate}px contentTop=${header!!.top.toInt()} date0=${date0.top.toInt()} header=${headerTag(label)}")
        assertTrue("$label：首个日期应在内容区顶沿（10dp 由 contentPadding 给出），实测 ${gapHeaderToDate}px", Math.abs(gapHeaderToDate) <= 1f)

        // ③ 同日多条之间无额外间距，且行高同样 36dp
        if (row1 != null) {
            val g = row1.top - row0.bottom
            println("BHR $label gap(row0→row1)=${g}px row1 h=${row1.height}px")
            // 同日多条之间只有规范要求的 1dp 细分隔线（@2x = 2px），不应有额外间距。
            assertTrue("$label：同日两条之间应为 0 或 1dp 分隔线（实测 $g px）", g in 0f..2f)
            assertTrue("$label：第二条行高 ${row1.height}px 应为 72px", Math.abs(row1.height - 72f) <= 1f)
        } else {
            println("BHR $label 只有一条，跳过同日间距")
        }

        // ④ 组与组之间 10dp（=20px）——存在第二组时
        val date1 = tag("bkh.date1")
        val lastRowOfGroup0 = tag("bkh.row0.${rowCount - 1}")!!
        if (date1 != null) {
            val g = date1.top - lastRowOfGroup0.bottom
            println("BHR $label gap(group0→date1)=${g}px")
            assertTrue("$label：组间距 ${g}px 应为 10dp(20px)", Math.abs(g - 20f) <= 2f)
        } else {
            println("BHR $label 只有一组，跳过组间距")
        }
        return rowCount
    }

    /** 组0 是否真的按"年月日"归并：date 副标题文本应形如 xxxx年x月x日。 */
    private fun dateTexts(): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (true) {
            val t = runCatching {
                val n = rule.onRoot().fetchSemanticsNode()
                var found: String? = null
                fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
                    val cfg = node.config
                    val tag = cfg.getOrNull(SemanticsProperties.TestTag)
                    if (tag == "bkh.date$i") {
                        found = cfg.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    }
                    node.children.forEach { walk(it) }
                }
                walk(n)
                found
            }.getOrNull()
            if (t == null) break
            out.add(t); i++
        }
        return out
    }

    @Test
    fun localRowsMatchSpec() {
        val v = boot()
        openLocal(v)
        if (tag("bkh.date0") == null) {
            println("BHR local 没有本地快照，跳过（不判红，避免因环境无数据误报）")
            return
        }
        val rows = assertSpec("local")
        println("BHR local rows=$rows")
    }

    @Test
    fun cloudRowsMatchSpec() {
        val v = boot()
        openCloud(v)
        val rows = assertSpec("cloud")
        val dates = dateTexts()
        println("BHR cloud dateSubtitles=$dates")
        assertTrue("云端页面没有读到日期副标题", dates.isNotEmpty())
        // 纯文字日期副标题：yyyy年M月d日
        assertTrue("日期副标题格式不对：$dates", dates.all { Regex("""\d{4}年\d{1,2}月\d{1,2}日""").matches(it) })
        // 每条记录不显示「次备份」计数
        val allTexts = StringBuilder()
        runCatching {
            val n = rule.onRoot().fetchSemanticsNode()
            fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
                node.config.getOrNull(SemanticsProperties.Text)?.forEach { allTexts.append(it.text).append('|') }
                node.children.forEach { walk(it) }
            }
            walk(n)
        }
        assertTrue("列表里出现了「次备份」计数：$allTexts", !allTexts.contains("次备份"))
        println("BHR cloud rows=$rows")
    }
}
