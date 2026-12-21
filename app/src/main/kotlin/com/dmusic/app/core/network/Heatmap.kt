package com.dmusic.app.core.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Exact 1:1 Kotlin port of ytm-rs's `src/heatmap.rs`:
 * Reshapes YouTube's `MARKER_TYPE_HEATMAP` (Most Replayed) curve using Pool Adjacent Violators
 * (`fallingFit`) to strip listener drop-off slope and reveal the song's real highlights,
 * plus monotone cubic (Fritsch-Carlson) interpolation `at(t)` for smooth Canvas drawing.
 */
data class TrackHeatmap(
    val points: List<Float>,
    val durationSec: Float,
    val peakFraction: Float?,
) {
    fun fits(secs: Float): Boolean = abs(durationSec - secs) <= max(secs * 0.05f, 5.0f)

    fun at(t: Float): Float {
        val n = points.size
        if (n == 0) return 0f
        if (n == 1) return points[0]
        val x = (t.coerceIn(0f, 1f) * n - 0.5f).coerceIn(0f, (n - 1).toFloat())
        val i = x.toInt().coerceIn(0, n - 2)
        val u = x - i.toFloat()

        fun slope(k: Int): Float {
            val a = points[(k - 1).coerceAtLeast(0)]
            val b = points[(k + 1).coerceAtMost(n - 1)]
            val l = points[k] - a
            val r = b - points[k]
            return if (l * r <= 0f) 0f else 2f * l * r / (l + r)
        }

        val y0 = points[i]
        val y1 = points[i + 1]
        val m0 = slope(i)
        val m1 = slope(i + 1)
        val u2 = u * u
        val u3 = u2 * u
        val y = (2f * u3 - 3f * u2 + 1f) * y0 +
            (u3 - 2f * u2 + u) * m0 +
            (-2f * u3 + 3f * u2) * y1 +
            (u3 - u2) * m1
        return y.coerceIn(0f, 1f)
    }

    companion object {
        private const val KEEP = 0.15f
        private const val PEAK_MIN = 0.03f

        fun parse(root: JsonObject): TrackHeatmap? {
            val mutations = root["frameworkUpdates"]?.jsonObject
                ?.get("entityBatchUpdate")?.jsonObject
                ?.get("mutations")?.jsonArray ?: return null

            val markersList = mutations.firstNotNullOfOrNull { m ->
                val list = m.jsonObject["payload"]?.jsonObject
                    ?.get("macroMarkersListEntity")?.jsonObject
                    ?.get("markersList")?.jsonObject
                if (list?.get("markerType")?.jsonPrimitive?.contentOrNull == "MARKER_TYPE_HEATMAP") list else null
            } ?: return null

            val markers = markersList["markers"]?.jsonArray ?: return null
            if (markers.size < 8) return null

            fun num(obj: JsonObject, key: String): Double? {
                val p = obj[key]?.jsonPrimitive ?: return null
                return p.doubleOrNull ?: p.contentOrNull?.toDoubleOrNull()
            }

            val raw = markers.map { m ->
                (num(m.jsonObject, "intensityScoreNormalized") ?: 0.0).toFloat()
            }
            val last = markers.last().jsonObject
            val startMs = num(last, "startMillis") ?: return null
            val durMs = num(last, "durationMillis") ?: return null
            val secs = ((startMs + durMs) / 1000.0).toFloat()
            return shape(raw, secs)
        }

        internal fun shape(raw: List<Float>, secs: Float): TrackHeatmap? {
            val n = raw.size
            if (n < 8 || !secs.isFinite() || secs <= 0f || raw.any { !it.isFinite() }) return null

            val y0 = raw.toMutableList()
            val start = min(y0[2], y0[3])
            y0[0] = start
            y0[1] = start
            y0[2] = start

            val y = FloatArray(n) { i ->
                (y0[(i - 1).coerceAtLeast(0)] + 2f * y0[i] + y0[(i + 1).coerceAtMost(n - 1)]) / 4f
            }
            val base = fallingFit(y)
            val over = FloatArray(n) { i -> y[i] - base[i] }
            val mixed = FloatArray(n) { i -> over[i] + KEEP * y[i] }

            var lo = Float.MAX_VALUE
            var hi = -Float.MAX_VALUE
            for (v in mixed) {
                if (v < lo) lo = v
                if (v > hi) hi = v
            }
            val span = max(hi - lo, 0.15f)
            val points = mixed.map { (it - lo) / span }

            var bestIdx = -1
            var bestOver = -Float.MAX_VALUE
            for (i in 0 until (n - 4)) {
                if (over[i] > bestOver) {
                    bestOver = over[i]
                    bestIdx = i
                }
            }
            val peak = if (bestIdx >= 0 && bestOver >= PEAK_MIN) {
                (bestIdx + 0.5f) / n.toFloat()
            } else null

            return TrackHeatmap(points = points, durationSec = secs, peakFraction = peak)
        }

        internal fun fallingFit(y: FloatArray): FloatArray {
            val sums = FloatArray(y.size)
            val counts = IntArray(y.size)
            var top = 0
            for (v in y) {
                sums[top] = v
                counts[top] = 1
                top++
                while (top >= 2) {
                    val avg0 = sums[top - 2] / counts[top - 2]
                    val avg1 = sums[top - 1] / counts[top - 1]
                    if (avg0 >= avg1) break
                    sums[top - 2] += sums[top - 1]
                    counts[top - 2] += counts[top - 1]
                    top--
                }
            }
            val out = FloatArray(y.size)
            var pos = 0
            for (i in 0 until top) {
                val avg = sums[i] / counts[i]
                repeat(counts[i]) {
                    out[pos++] = avg
                }
            }
            return out
        }
    }
}
