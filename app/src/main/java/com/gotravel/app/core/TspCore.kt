package com.gotravel.app.core

object TspCore {

    fun solve(matrix: DoubleArray, n: Int, start: Int): IntArray {
        require(n >= 1) { "n >= 1" }
        require(start in 0 until n) { "start in range" }
        require(matrix.size == n * n) { "matrix n*n" }
        if (n == 1) return intArrayOf(start)

        val movable = (0 until n).filter { it != start }.toIntArray()
        return when {
            movable.size <= 8 -> bruteForce(matrix, n, start, movable)
            movable.size <= 11 -> bruteForcePruned(matrix, n, start, movable)
            else -> nearestNeighborPlusTwoOpt(matrix, n, start, movable, orOpt = movable.size > 20)
        }
    }

    fun totalDistance(order: IntArray, matrix: DoubleArray): Double {
        var sum = 0.0
        for (i in 0 until order.size - 1) sum += matrix[order[i] * order.size + order[i + 1]]
        return sum
    }

    fun reorderLocally(matrix: DoubleArray, n: Int, start: Int, current: IntArray): IntArray {
        val order = current.copyOf()
        twoOptSweep(matrix, order)
        return order
    }

    fun extraKm(matrix: DoubleArray, recommended: IntArray, current: IntArray): Double {
        val diff = totalDistance(current, matrix) - totalDistance(recommended, matrix)
        return if (diff > 0.05) diff else 0.0
    }

    private fun bruteForce(matrix: DoubleArray, n: Int, start: Int, movable: IntArray): IntArray {
        val perm = movable.copyOf()
        var bestOrder = intArrayOf(start) + perm
        var best = totalDistance(bestOrder, matrix)
        permuteAll(perm) { p ->
            val order = intArrayOf(start) + p
            val d = totalDistance(order, matrix)
            if (d < best) { best = d; bestOrder = order }
        }
        return bestOrder
    }

    private fun bruteForcePruned(matrix: DoubleArray, n: Int, start: Int, movable: IntArray): IntArray {
        val best = doubleArrayOf(Double.MAX_VALUE)
        val bestHolder = arrayOf(intArrayOf(start))
        val path = ArrayList<Int>(movable.size)
        val used = BooleanArray(n)
        used[start] = true

        fun dfs(cost: Double) {
            if (path.size == movable.size) {
                val full = intArrayOf(start) + path.toIntArray()
                val total = totalDistance(full, matrix)
                if (total < best[0]) { best[0] = total; bestHolder[0] = full }
                return
            }
            for (v in movable) {
                if (used[v]) continue
                val prev = path.lastOrNull() ?: start
                val nc = cost + matrix[prev * n + v]
                if (nc > best[0]) continue
                used[v] = true
                path.add(v)
                dfs(nc)
                path.removeAt(path.lastIndex)
                used[v] = false
            }
        }
        dfs(0.0)
        return bestHolder[0]
    }

    private fun nearestNeighborPlusTwoOpt(
        matrix: DoubleArray, n: Int, start: Int, movable: IntArray,
        orOpt: Boolean
    ): IntArray {
        val order = ArrayList<Int>(n)
        order.add(start)
        val used = BooleanArray(n); used[start] = true
        var current = start
        for (next in movable) {
            if (used[next]) continue
            var bestNext = -1
            var bestDist = Double.MAX_VALUE
            for (v in movable) {
                if (used[v]) continue
                val d = matrix[current * n + v]
                if (d.isNaN() || d.isInfinite()) continue
                if (d < bestDist) { bestDist = d; bestNext = v }
            }
            // 距离全是 NaN/Inf 时不能让路径提前截断，否则后面会越界；随便取一个未访问点继续
            if (bestNext < 0) bestNext = movable.firstOrNull { !used[it] } ?: -1
            if (bestNext < 0) break
            used[bestNext] = true
            order.add(bestNext)
            current = bestNext
        }
        // 兜底：保证顺序覆盖所有节点（长度与矩阵维度一致）
        for (v in movable) {
            if (!used[v]) { used[v] = true; order.add(v) }
        }
        val arr = order.toIntArray()
        var improved = true
        while (improved) {
            improved = false
            val size = arr.size
            for (i in 1 until size - 1) {
                for (j in i + 1 until size) {
                    if (twoOptGain(matrix, arr, i, j) > 1e-9) {
                        reverseRange(arr, i, j)
                        improved = true
                    }
                }
            }
            if (orOpt) improved = improved || orOptSweep(matrix, arr)
        }
        return arr
    }

    private fun twoOptGain(matrix: DoubleArray, order: IntArray, i: Int, j: Int): Double {
        val n = order.size
        if (i < 1 || j >= n || i >= j) return 0.0
        if (matrix.size != n * n) return 0.0
        val a = order[i - 1]; val b = order[i]
        val c = order[j]; val d = if (j + 1 < n) order[j + 1] else -1
        val old = matrix[a * n + b] + if (d >= 0) matrix[c * n + d] else 0.0
        val neu = matrix[a * n + c] + if (d >= 0) matrix[b * n + d] else 0.0
        if (old.isNaN() || neu.isNaN()) return 0.0
        return old - neu
    }

    private fun reverseRange(order: IntArray, i: Int, j: Int) {
        var l = i; var r = j
        while (l < r) {
            val t = order[l]; order[l] = order[r]; order[r] = t
            l++; r--
        }
    }

    private fun orOptSweep(matrix: DoubleArray, order: IntArray): Boolean {
        val n = order.size
        var improved = false
        for (i in 1 until n) {
            val prev = order[i - 1]; val cur = order[i]
            val next = if (i + 1 < n) order[i + 1] else -1
            val removeGain = matrix[prev * n + cur] + if (next >= 0) matrix[cur * n + next] else 0.0 -
                    (if (next >= 0) matrix[prev * n + next] else 0.0)
            if (removeGain <= 1e-9) continue
            for (j in i + 2 until n) {
                val a = order[j - 1]; val b = order[j]
                val insertCost = matrix[a * n + cur] + matrix[cur * n + b] - matrix[a * n + b]
                if (removeGain - insertCost > 1e-9) {
                    for (k in i until n - 1) order[k] = order[k + 1]
                    for (k in n - 1 downTo j) order[k] = order[k - 1]
                    order[j - 1] = cur
                    improved = true
                    break
                }
            }
        }
        return improved
    }

    private fun twoOptSweep(matrix: DoubleArray, order: IntArray) {
        var improved = true
        while (improved) {
            improved = false
            for (i in 1 until order.size - 1) {
                for (j in i + 1 until order.size) {
                    if (twoOptGain(matrix, order, i, j) > 1e-9) {
                        reverseRange(order, i, j)
                        improved = true
                    }
                }
            }
        }
    }

    private fun permuteAll(arr: IntArray, block: (IntArray) -> Unit) {
        val n = arr.size
        val c = IntArray(n)
        block(arr)
        var i = 0
        while (i < n) {
            if (c[i] < i) {
                if (i % 2 == 0) { val t = arr[0]; arr[0] = arr[i]; arr[i] = t }
                else { val t = arr[c[i]]; arr[c[i]] = arr[i]; arr[i] = t }
                block(arr)
                c[i]++
                i = 0
            } else {
                c[i] = 0
                i++
            }
        }
    }
}
