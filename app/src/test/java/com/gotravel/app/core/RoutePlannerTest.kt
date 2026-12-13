package com.gotravel.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行程主线验收：真实耗时 → 时间模拟 → 住宿点自动分段 → 闭馆提示。
 * 这条链路是产品差异化的全部，必须能在 JVM 上验证，不依赖真机。
 */
class RoutePlannerTest {

    private fun matrixOf(n: Int, kmPerLeg: Double, minPerLeg: Double): MatrixResult {
        val km = DoubleArray(n * n) { if (it / n == it % n) 0.0 else kmPerLeg }
        val min = DoubleArray(n * n) { if (it / n == it % n) 0.0 else minPerLeg }
        return MatrixResult(km, min, road = true)
    }

    private val sea = PlanPoint("a", "大梅沙", 22.59, 114.30, "sight", visitMinutes = 90, closeTime = "18:00")
    private val hotel = PlanPoint("h", "南山酒店", 22.52, 113.93, "hotel", visitMinutes = 0)
    private val window = PlanPoint("c", "世界之窗", 22.53, 113.97, "sight", visitMinutes = 90, closeTime = "18:00")

    /** 住宿点插在中间 → 自动切成两天，第一天以住宿点收尾 */
    @Test
    fun hotelSplitsIntoDays() {
        val m = matrixOf(4, kmPerLeg = 10.0, minPerLeg = 30.0)
        val plan = RoutePlanner.reflow(m, "当前位置", listOf(sea, hotel, window), intArrayOf(0, 1, 2, 3))

        assertEquals(2, plan.days.size)
        assertEquals(3, plan.days[0].rows.size) // 起点 + 大梅沙 + 酒店
        assertEquals(1, plan.days[1].rows.size) // 世界之窗
        assertTrue("第一天以住宿点收尾", plan.days[0].rows.last().isHotel)
        assertEquals(150, plan.days[0].totalMinutes) // 30 路 + 90 玩 + 30 路
        assertEquals(120, plan.days[1].totalMinutes) // 30 路 + 90 玩
        assertEquals(30.0, plan.totalKm, 0.001)
        assertEquals(0, plan.rows[0].seq) // 起点序号 0
        assertEquals(3, plan.days[1].rows[0].seq) // 序号全行程连续
    }

    /** 到达时间晚于闭馆 → 该行标 LATE，但顺序不变（只提示不重排） */
    @Test
    fun lateArrivalIsFlaggedNotReordered() {
        val m = matrixOf(2, kmPerLeg = 10.0, minPerLeg = 30.0)
        val early = PlanPoint("e", "早点关门的地方", 22.6, 114.0, "sight", visitMinutes = 60, closeTime = "09:00")
        val plan = RoutePlanner.reflow(m, "当前位置", listOf(early), intArrayOf(0, 1))

        assertEquals(RowState.LATE, plan.rows[1].state)
        assertEquals(540, plan.rows[1].closeLimit) // 09:00
        assertEquals("09:30", RoutePlanner.formatClock(plan.rows[1].arrive))
        assertEquals(2, plan.rows.size) // 起点 + 1 个点，顺序没被动过
    }

    /** 超过 8 小时的当天标 busy，但行顺序与总里程不受影响 */
    @Test
    fun busyDayFlagged() {
        val m = matrixOf(2, kmPerLeg = 20.0, minPerLeg = 40.0)
        val long = PlanPoint("l", "要玩很久的", 22.6, 114.0, "sight", visitMinutes = 8 * 60)
        val plan = RoutePlanner.reflow(m, "当前位置", listOf(long), intArrayOf(0, 1))

        // 40 路 + 480 玩 = 520 分钟 > 480
        assertTrue(plan.days[0].busy)
        assertEquals(520, plan.days[0].totalMinutes)
    }

    /** 求解入口：起点固定第 0 位，且返回的点位数量正确 */
    @Test
    fun solveKeepsStartFirst() {
        val m = matrixOf(5, 3.0, 10.0)
        val pts = listOf(sea, hotel, window, PlanPoint("d", "某公园", 22.5, 113.9, "park"))
        val plan = RoutePlanner.plan(m, "当前位置", pts)
        assertEquals(0, plan.order[0])
        assertEquals(5, plan.order.size)
        assertEquals(5, plan.rows.size) // 起点 + 4 个点
    }
}
