package com.gotravel.app.core

data class PlanPoint(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val category: String,
    val address: String? = null,
    val visitMinutes: Int = 60,
    val openTime: String? = null,
    val closeTime: String? = null,
    val closedDays: String? = null
) {
    val isHotel: Boolean get() = category == "hotel"
}

enum class RowState { START, NORMAL, LATE }

data class PlanRow(

    val point: PlanPoint?,
    val startLabel: String,
    val dayIndex: Int,

    val seq: Int,
    val startsDay: Boolean,
    val arrive: Int,
    val leave: Int,
    val stayMinutes: Int,

    val legKm: Double,
    val legMin: Double,
    val state: RowState,
    val closeLimit: Int?,
    val isHotel: Boolean
)

data class DayPlan(
    val index: Int,
    val rows: List<PlanRow>,
    val totalMinutes: Int,
    val busy: Boolean,
    val lateRow: PlanRow?
)

data class PlanResult(
    val days: List<DayPlan>,
    val rows: List<PlanRow>,
    val totalKm: Double,
    val road: Boolean,

    val order: IntArray
)

object RoutePlanner {

    const val DAY_START_MIN = 9 * 60
    const val BUSY_MIN = 8 * 60

    fun plan(matrix: MatrixResult, startLabel: String, points: List<PlanPoint>): PlanResult {
        val m = matrix.km
        val minutes = matrix.minutes
        val n = points.size + 1
        val order = TspCore.solve(m, n, 0)

        val rows = ArrayList<PlanRow>(n)
        val days = ArrayList<DayPlan>()
        var dayRows = ArrayList<PlanRow>()
        var dayIndex = 1
        var clock = DAY_START_MIN
        var dayTravel = 0.0
        var seq = 0

        fun closeDay() {
            if (dayRows.isEmpty()) return
            val total = clock - DAY_START_MIN
            val busy = total > BUSY_MIN
            days.add(
                DayPlan(
                    index = dayIndex,
                    rows = dayRows,
                    totalMinutes = total,
                    busy = busy,
                    lateRow = dayRows.firstOrNull { it.state == RowState.LATE }
                )
            )
        }

        for (k in order.indices) {
            val idx = order[k]
            val prevIdx = if (k == 0) idx else order[k - 1]
            val legKm = if (k == 0) 0.0 else m[prevIdx * n + idx]
            val legMin = if (k == 0) 0.0 else minutes[prevIdx * n + idx]
            if (k > 0) {
                clock += legMin.toInt()
                dayTravel += legKm
            }

            if (idx == 0) {
                val row = PlanRow(
                    point = null, startLabel = startLabel, dayIndex = dayIndex, seq = 0,
                    startsDay = true, arrive = clock, leave = clock, stayMinutes = 0,
                    legKm = 0.0, legMin = 0.0, state = RowState.START,
                    closeLimit = null, isHotel = false
                )
                rows.add(row); dayRows.add(row)
                continue
            }

            val p = points[idx - 1]
            val arrive = clock
            val closeLimit = parseClock(p.closeTime)
            // 不分天：只有前 24 小时内的钟点才算得准，之后再比关店时间没有意义
            val late = closeLimit != null && arrive < 1440 && (arrive % 1440) > closeLimit
            clock += maxOf(p.visitMinutes, 0)
            seq += 1

            val row = PlanRow(
                point = p, startLabel = startLabel, dayIndex = dayIndex, seq = seq,
                startsDay = dayRows.isEmpty(), arrive = arrive, leave = clock,
                stayMinutes = maxOf(p.visitMinutes, 0),
                legKm = legKm, legMin = legMin,
                state = if (late) RowState.LATE else RowState.NORMAL,
                closeLimit = closeLimit, isHotel = p.isHotel
            )
            rows.add(row); dayRows.add(row)
        }
        closeDay()

        return PlanResult(
            days = days,
            rows = rows,
            totalKm = TspCore.totalDistance(order, m),
            road = matrix.road,
            order = order
        )
    }

    fun reflow(matrix: MatrixResult, startLabel: String, points: List<PlanPoint>, order: IntArray): PlanResult {
        val m = matrix.km
        val minutes = matrix.minutes
        val n = points.size + 1
        val rows = ArrayList<PlanRow>(n)
        val days = ArrayList<DayPlan>()
        var dayRows = ArrayList<PlanRow>()
        var dayIndex = 1
        var clock = DAY_START_MIN
        var seq = 0

        fun closeDay() {
            if (dayRows.isEmpty()) return
            days.add(
                DayPlan(dayIndex, dayRows, clock - DAY_START_MIN, clock - DAY_START_MIN > BUSY_MIN,
                    dayRows.firstOrNull { it.state == RowState.LATE })
            )
        }

        for (k in order.indices) {
            val idx = order[k]
            val prevIdx = if (k == 0) idx else order[k - 1]
            val legKm = if (k == 0) 0.0 else m[prevIdx * n + idx]
            val legMin = if (k == 0) 0.0 else minutes[prevIdx * n + idx]
            if (k > 0) clock += legMin.toInt()

            if (idx == 0) {
                val row = PlanRow(null, startLabel, dayIndex, 0, true, clock, clock, 0, 0.0, 0.0,
                    RowState.START, null, false)
                rows.add(row); dayRows.add(row); continue
            }
            val p = points[idx - 1]
            val arrive = clock
            val closeLimit = parseClock(p.closeTime)
            val late = closeLimit != null && arrive < 1440 && (arrive % 1440) > closeLimit
            clock += maxOf(p.visitMinutes, 0)
            seq += 1
            val row = PlanRow(p, startLabel, dayIndex, seq, dayRows.isEmpty(), arrive, clock,
                maxOf(p.visitMinutes, 0), legKm, legMin,
                if (late) RowState.LATE else RowState.NORMAL, closeLimit, p.isHotel)
            rows.add(row); dayRows.add(row)
        }
        closeDay()

        return PlanResult(days, rows, TspCore.totalDistance(order, m), matrix.road, order)
    }

    fun parseClock(s: String?): Int? {
        if (s.isNullOrBlank()) return null
        val first = s.split("-", "~", "—").firstOrNull()?.trim() ?: return null
        val parts = first.split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun formatClock(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun formatDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h <= 0 -> "$m 分钟"
            m == 0 -> "$h 小时"
            else -> "$h 小时 $m 分"
        }
    }
}
