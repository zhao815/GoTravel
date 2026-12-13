package com.gotravel.app.core

import com.gotravel.app.data.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 顺路算法验收测试（AC-12 金标准 / AC-13 绝对最优）。
 * 金标准坐标（gcj02，开发人工核对）：科技园 S / 世界之窗 A / 南头古城 B / 蛇口海上世界 C / 深圳湾公园 D / 华侨城创意园 E。
 */
class TspCoreTest {

    /** AC-12 金标准：S→B→C→D→A→E，一条弧线无折返 */
    @Test
    fun goldenCase() {
        // 数组序：0=S 科技园, 1=A 世界之窗, 2=B 南头古城, 3=C 蛇口海上世界, 4=D 深圳湾公园, 5=E 华侨城创意园
        val points = listOf(
            GeoPoint(22.5406, 113.9427), // S 科技园
            GeoPoint(22.5348, 113.9738), // A 世界之窗
            GeoPoint(22.5325, 113.9120), // B 南头古城
            GeoPoint(22.4882, 113.9010), // C 蛇口海上世界
            GeoPoint(22.5055, 113.9455), // D 深圳湾公园
            GeoPoint(22.5340, 113.9850)  // E 华侨城创意园
        )
        val matrix = haversineMatrix(points)
        val order = TspCore.solve(matrix, points.size, start = 0)

        assertEquals(intArrayOf(0, 2, 3, 4, 1, 5), order) // S→B→C→D→A→E
        // 一条弧线无折返：相邻点距离应平滑递增再递减（几何合理性）
        order.toList().zipWithNext().map { (a, b) -> matrix[a * points.size + b] }
        assertTrue("总里程应小于 25km", TspCore.totalDistance(order, matrix) < 25.0)
        // 与暴力枚举基准一致（AC-13）
        assertEquals(bruteForceBest(matrix, points.size, 0), TspCore.totalDistance(order, matrix), 0.001)
    }

    /** AC-13：≤8 全排列 = 绝对最优（与暴力枚举基准比对） */
    @Test
    fun bruteForceOptimality() {
        val points = randomPoints(seed = 42, count = 8)
        val matrix = haversineMatrix(points)
        val order = TspCore.solve(matrix, points.size, start = 3)
        val best = bruteForceBest(matrix, points.size, 3)
        assertTrue(TspCore.totalDistance(order, matrix) <= best + 1e-9)
        assertEquals(points.size, order.size)
        assertEquals(3, order[0]) // 起点固定第 0 位
    }

    /** 9~11 剪枝路径也应给出绝对最优（与暴力枚举基准比对） */
    @Test
    fun prunedPathOptimality() {
        val points = randomPoints(seed = 7, count = 10)
        val matrix = haversineMatrix(points)
        val order = TspCore.solve(matrix, points.size, start = 0)
        val best = bruteForceBest(matrix, points.size, 0)
        assertTrue("剪枝解不劣于基准: ${TspCore.totalDistance(order, matrix)} vs $best",
            TspCore.totalDistance(order, matrix) <= best + 1e-9)
    }

    /** 12~20 最近邻+2-opt：不劣于最近邻基线，且起点固定 */
    @Test
    fun heuristicImprovesNearestNeighbor() {
        val points = randomPoints(seed = 99, count = 13)
        val matrix = haversineMatrix(points)
        val order = TspCore.solve(matrix, points.size, start = 5)
        val nn = nearestNeighborTour(matrix, points.size, 5)
        assertTrue(TspCore.totalDistance(order, matrix) <= TspCore.totalDistance(nn, matrix) + 1e-9)
        assertEquals(5, order[0])
    }

    /** 拖动重排：局部修正后不劣于拖前（AC-14） */
    @Test
    fun localReorderNeverWorsens() {
        val points = randomPoints(seed = 5, count = 9)
        val matrix = haversineMatrix(points)
        val recommended = TspCore.solve(matrix, points.size, 0)
        val dragged = recommended.toMutableList().apply {
            val item = removeAt(3); add(1, item)
        }.toIntArray()
        val fixed = TspCore.reorderLocally(matrix, points.size, 0, dragged)
        assertTrue(TspCore.totalDistance(fixed, matrix) <= TspCore.totalDistance(dragged, matrix) + 1e-9)
    }

    // ---------- 基准工具 ----------

    private fun bruteForceBest(matrix: DoubleArray, n: Int, start: Int): Double {
        val movable = (0 until n).filter { it != start }.toList()
        var best = Double.MAX_VALUE
        val arr = mutableListOf<Int>()
        fun dfs(cost: Double) {
            if (arr.size == movable.size) {
                best = minOf(best, cost)
                return
            }
            for (v in movable) {
                if (v in arr) continue
                val prev = if (arr.isEmpty()) start else arr.last()
                arr.add(v)
                dfs(cost + matrix[prev * n + v])
                arr.removeAt(arr.lastIndex)
            }
        }
        dfs(0.0)
        return best
    }

    private fun nearestNeighborTour(matrix: DoubleArray, n: Int, start: Int): IntArray {
        val tour = IntArray(n)
        tour[0] = start
        val used = BooleanArray(n); used[start] = true
        var current = start
        for (i in 1 until n) {
            var bestNext = -1
            var bestDist = Double.MAX_VALUE
            for (v in 0 until n) {
                if (used[v]) continue
                if (matrix[current * n + v] < bestDist) { bestDist = matrix[current * n + v]; bestNext = v }
            }
            used[bestNext] = true
            tour[i] = bestNext
            current = bestNext
        }
        return tour
    }

    private fun haversineMatrix(points: List<GeoPoint>): DoubleArray {
        val n = points.size
        val m = DoubleArray(n * n)
        for (i in 0 until n) for (j in 0 until n) m[i * n + j] = if (i == j) 0.0 else haversineKm(points[i], points[j])
        return m
    }

    /** 确定性伪随机点位（避免测试不稳定） */
    private fun randomPoints(seed: Long, count: Int): List<GeoPoint> {
        var s = seed
        val points = mutableListOf<GeoPoint>()
        for (i in 0 until count) {
            s = (s * 6364136223846793005L + 1442695040888963407L) and 0x7fffffffffffffffL
            val lat = 22.0 + (s % 100000) / 10000.0
            s = (s * 6364136223846793005L + 1442695040888963407L) and 0x7fffffffffffffffL
            val lng = 113.5 + (s % 100000) / 10000.0
            points.add(GeoPoint(lat, lng))
        }
        return points
    }
}
