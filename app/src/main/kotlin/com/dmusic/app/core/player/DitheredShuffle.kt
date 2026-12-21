package com.dmusic.app.core.player

import com.dmusic.app.core.model.Track
import java.util.PriorityQueue
import kotlin.random.Random

/**
 * Kotlin port of ytm-rs's `src/ui/shuffle.rs` (Spotify's 2014 dithered shuffle):
 * Spreads each artist's tracks evenly across the queue (and alternates their albums)
 * so the same artist never plays twice in a row whenever any valid ordering exists.
 */
object DitheredShuffle {

    fun shuffleTracks(
        tracks: List<Track>,
        before: List<Track> = emptyList(),
        seed: Long = System.nanoTime(),
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val rng = Random(seed)
        val artistGroups = groupIndices(tracks.indices.map { i -> i to artistKey(tracks[i]) })

        // Within each artist, spread albums evenly and shuffle inside each album
        val perArtistOrder: List<List<Int>> = artistGroups.map { indices ->
            val albums = groupIndices(indices.map { i -> i to normKey(tracks[i].album?.name) })
                .map { it.shuffled(rng) }
            mergeGroups(albums, last = null, rng = rng)
        }

        // Check if `before` ended with one of these artists so we avoid repeating it right away
        val lastBeforeArtist = before.lastOrNull()?.let(::artistKey)
        val lastInfo: Pair<Int, Int>? = if (lastBeforeArtist != null) {
            val gIdx = artistGroups.indexOfFirst { grp -> artistKey(tracks[grp.first()]) == lastBeforeArtist }
            if (gIdx >= 0) {
                val runLen = before.asReversed().takeWhile { artistKey(it) == lastBeforeArtist }.size
                gIdx to runLen
            } else null
        } else null

        val mergedIndices = mergeGroups(perArtistOrder, last = lastInfo, rng = rng)
        return mergedIndices.map { tracks[it] }
    }

    /**
     * Keeps high-priority scored tracks near the front while preventing back-to-back repeats
     * of the same artist (and avoiding immediately repeating `seedArtist` on slot 0 when alternatives exist).
     */
    fun spaceScoredRecommendations(
        ranked: List<Track>,
        seedArtist: String?,
        maxPerArtist: Int = 2,
    ): List<Track> {
        if (ranked.size <= 1) return ranked
        val remaining = ranked.toMutableList()
        val out = ArrayList<Track>(ranked.size)
        val artistCounts = HashMap<String, Int>()
        var prevArtist = normKey(seedArtist)

        while (remaining.isNotEmpty()) {
            // Prefer the highest-ranked track whose artist != prevArtist and count < maxPerArtist
            var pickIdx = remaining.indexOfFirst { t ->
                val ak = artistKey(t)
                (ak == null || ak != prevArtist) && (ak == null || (artistCounts[ak] ?: 0) < maxPerArtist)
            }
            // Fallback 1: relax maxPerArtist cap, still avoid back-to-back artist repeat
            if (pickIdx < 0) {
                pickIdx = remaining.indexOfFirst { t ->
                    val ak = artistKey(t)
                    ak == null || ak != prevArtist
                }
            }
            // Fallback 2: only same-artist tracks left
            if (pickIdx < 0) pickIdx = 0

            val chosen = remaining.removeAt(pickIdx)
            val ak = artistKey(chosen)
            if (ak != null) {
                artistCounts[ak] = (artistCounts[ak] ?: 0) + 1
            }
            prevArtist = ak
            out.add(chosen)
        }
        return out
    }

    private data class Front(val place: Double, val group: Int, val at: Int) : Comparable<Front> {
        override fun compareTo(other: Front): Int {
            val c = place.compareTo(other.place)
            return if (c != 0) c else group.compareTo(other.group)
        }
    }

    private data class GroupSize(val left: Int, val group: Int) : Comparable<GroupSize> {
        override fun compareTo(other: GroupSize): Int {
            val c = other.left.compareTo(left) // max-heap by remaining size
            return if (c != 0) c else group.compareTo(other.group)
        }
    }

    private fun mergeGroups(
        groups: List<List<Int>>,
        last: Pair<Int, Int>?,
        rng: Random,
    ): List<Int> {
        val placed: List<List<Pair<Double, Int>>> = groups.map { dither(it, rng) }
        val total = placed.sumOf { it.size }
        if (total == 0) return emptyList()

        val most = placed.indices.maxOf { g ->
            val qLen = placed[g].size
            val ahead = if (last != null && last.first == g) last.second else 0
            val denom = (total - qLen + 1).coerceAtLeast(1)
            ceilDiv(qLen + ahead, denom)
        }.coerceAtLeast(1)

        val taken = IntArray(placed.size)
        fun leftIn(g: Int): Int = placed[g].size - taken[g]

        val fronts = PriorityQueue<Front>()
        val sizes = PriorityQueue<GroupSize>()
        placed.forEachIndexed { g, q ->
            if (q.isNotEmpty()) {
                fronts.add(Front(q[0].first, g, 0))
                sizes.add(GroupSize(q.size, g))
            }
        }

        val order = ArrayList<Int>(total)
        var prevGroup = last?.first

        for (left in total downTo 1) {
            while (sizes.isNotEmpty() && sizes.peek()!!.left != leftIn(sizes.peek()!!.group)) {
                sizes.poll()
            }
            val topSize = sizes.peek()
            val tight = if (topSize != null && topSize.left > most * (left - topSize.left)) {
                topSize.group
            } else null

            val chosenGroup = tight
                ?: earliest(fronts, taken, skip = prevGroup)
                ?: earliest(fronts, taken, skip = null)
                ?: break

            val idxInGroup = taken[chosenGroup]
            order.add(placed[chosenGroup][idxInGroup].second)
            taken[chosenGroup] = idxInGroup + 1
            prevGroup = chosenGroup

            val nextPos = taken[chosenGroup]
            if (nextPos < placed[chosenGroup].size) {
                fronts.add(Front(placed[chosenGroup][nextPos].first, chosenGroup, nextPos))
            }
            val rem = leftIn(chosenGroup)
            if (rem > 0) {
                sizes.add(GroupSize(rem, chosenGroup))
            }
        }
        return order
    }

    private fun earliest(fronts: PriorityQueue<Front>, taken: IntArray, skip: Int?): Int? {
        var held: Front? = null
        var found: Int? = null
        while (fronts.isNotEmpty()) {
            val f = fronts.peek()!!
            if (f.at != taken[f.group]) {
                fronts.poll()
            } else if (skip != null && f.group == skip && held == null) {
                held = fronts.poll()
            } else {
                found = f.group
                break
            }
        }
        if (held != null) fronts.add(held)
        return found
    }

    private fun dither(items: List<Int>, rng: Random): List<Pair<Double, Int>> {
        if (items.isEmpty()) return emptyList()
        val n = items.size.toDouble()
        val start = rng.nextDouble()
        return items.mapIndexed { j, idx ->
            val pos = (j + start + (rng.nextDouble() - 0.5) * 0.2) / n
            pos to idx
        }
    }

    private fun groupIndices(items: List<Pair<Int, String?>>): List<List<Int>> {
        val map = HashMap<String, Int>()
        val out = mutableListOf<MutableList<Int>>()
        for ((idx, key) in items) {
            if (key == null) {
                out.add(mutableListOf(idx))
            } else {
                val g = map[key]
                if (g != null) {
                    out[g].add(idx)
                } else {
                    map[key] = out.size
                    out.add(mutableListOf(idx))
                }
            }
        }
        return out
    }

    private fun ceilDiv(a: Int, b: Int): Int = (a + b - 1) / b

    private fun artistKey(t: Track): String? = normKey(t.artists.firstOrNull()?.name)

    private fun normKey(s: String?): String? = s?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
}
