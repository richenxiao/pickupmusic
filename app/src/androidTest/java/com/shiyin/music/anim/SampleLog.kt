package com.shiyin.music.anim

/**
 * 断言样本数的旁路登记。
 *
 * 为什么要它：红线是"绿必须附样本数"。样本数为 0 的"绿"等于没判（2026-11 那轮
 * 封面断言全绿其实一块像素都没在跟踪）。让每条断言把"这一判定用了几帧/几个点"
 * 登记进来，`MatrixTest.report()` 在打印每一格时把数字一起带出来 —— 不用给每个
 * 调用点加参数，也就不存在"漏填"的格子。
 *
 * 用法：断言函数体里 `SampleLog.put("A1", pts.size)`；report() 打印后 `takeAll()` 清空。
 * 同一个 id 在一格内可能被登记多次（比如 A1 既判封面又判文字），按**登记顺序**排队，
 * report() 再按标签出现顺序逐个取走 —— 2026-11 之前 report 用整串标签去查
 * （`A1封面` 查不到 `A1`），所有格子都印成 n=0，等于把样本数这一栏作废了。
 */
object SampleLog {
    private val map = LinkedHashMap<String, MutableList<Int>>()

    fun put(id: String, n: Int) {
        map.getOrPut(id) { ArrayList() }.add(n)
    }

    /** 取走并清空（每次 report 一格后调用）。每个 id 一个按登记顺序排列的样本数列表。 */
    fun takeAll(): Map<String, List<Int>> {
        val copy = map.mapValues { it.value.toList() }
        map.clear()
        return copy
    }
}
