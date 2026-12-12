package com.gemquest.game

import kotlin.random.Random

/**
 * Deterministic, UI-independent match-3 rules for GemQuest.
 * Tile encoding: "💎" for a normal gem, "💎~H" for a horizontal blast,
 * "💎~V" for a vertical blast, "💎~B" for a 3x3 bomb and "🌈" for a color bomb.
 */
internal object Match3Engine {
    private val colors = listOf("💎", "🔥", "💧", "🌿", "⚡", "🔮")
    private const val SIZE = 8

    data class Result(
        val board: List<List<String>>,
        val points: Int,
        val removed: Int,
        val cascades: Int,
        val specialCreated: String? = null,
        val valid: Boolean = true,
        val collected: Map<String, Int> = emptyMap(),
        val animationFrames: List<List<List<String>>> = emptyList()
    )

    fun color(tile: String): String = if (tile == "🌈") tile else tile.substringBefore("~")
    fun special(tile: String): String = tile.substringAfter("~", "")
    fun display(tile: String): String = when (special(tile)) {
        "H", "V" -> "⚡"
        "B" -> "💥"
        else -> if (tile == "🌈") "🌈" else color(tile)
    }

    fun newBoard(): List<List<String>> {
        repeat(500) {
            val b = MutableList(SIZE) { MutableList(SIZE) { "" } }
            for (r in 0 until SIZE) for (c in 0 until SIZE) {
                val choices = colors.filter { g ->
                    !(c >= 2 && color(b[r][c - 1]) == g && color(b[r][c - 2]) == g) &&
                    !(r >= 2 && color(b[r - 1][c]) == g && color(b[r - 2][c]) == g)
                }
                b[r][c] = choices.random()
            }
            if (hasMove(b)) return b.map { it.toList() }
        }
        return List(SIZE) { r -> List(SIZE) { c -> colors[(r + c) % colors.size] } }
    }

    fun swap(input: List<List<String>>, fr: Int, fc: Int, tr: Int, tc: Int): Result {
        if (input.size != SIZE || input.any { it.size != SIZE } ||
            !isAdjacent(fr, fc, tr, tc) ||
            fr !in 0 until SIZE || tr !in 0 until SIZE || fc !in 0 until SIZE || tc !in 0 until SIZE) {
            return Result(input, 0, 0, 0, valid = false)
        }
        val b = input.map { it.toMutableList() }.toMutableList()
        val temp = b[fr][fc]; b[fr][fc] = b[tr][tc]; b[tr][tc] = temp

        // Color bomb + any gem: clear every gem of the swapped gem's color.
        if (input[fr][fc] == "🌈" || input[tr][tc] == "🌈") {
            val bothRainbow = input[fr][fc] == "🌈" && input[tr][tc] == "🌈"
            val target = if (input[fr][fc] == "🌈") color(input[tr][tc]) else color(input[fr][fc])
            val removed = mutableSetOf<Pair<Int, Int>>()
            for (r in 0 until SIZE) for (c in 0 until SIZE) {
                if (bothRainbow || color(b[r][c]) == target || b[r][c] == "🌈") removed.add(r to c)
            }
            return settle(b, removed, null)
        }

        val runs = findRuns(b)
        val seed = runs.cells.toMutableSet()
        if (special(b[fr][fc]).isNotEmpty()) seed.add(fr to fc)
        if (special(b[tr][tc]).isNotEmpty()) seed.add(tr to tc)
        if (seed.isEmpty()) return Result(input, 0, 0, 0, valid = false)
        val createdAt = tr to tc
        val created = if (special(b[fr][fc]).isEmpty() && special(b[tr][tc]).isEmpty())
            chooseSpecial(runs, createdAt, b) else null
        val preserve = if (created != null) createdAt else null
        val first = settle(b, seed, preserve, created)
        return first
    }

    fun useHammer(input: List<List<String>>, row: Int, col: Int): Result {
        if (row !in 0 until SIZE || col !in 0 until SIZE) return Result(input, 0, 0, 0, valid = false)
        val cells = mutableSetOf<Pair<Int, Int>>()
        for (r in (row - 1)..(row + 1)) for (c in (col - 1)..(col + 1))
            if (r in 0 until SIZE && c in 0 until SIZE) cells.add(r to c)
        return settle(input.map { it.toMutableList() }.toMutableList(), cells, null)
    }

    fun useRainbow(input: List<List<String>>): Result {
        val counts = colors.associateWith { g -> input.flatten().count { color(it) == g } }
        val target = counts.maxByOrNull { it.value }?.key ?: colors.first()
        val cells = mutableSetOf<Pair<Int, Int>>()
        for (r in 0 until SIZE) for (c in 0 until SIZE) if (color(input[r][c]) == target) cells.add(r to c)
        return settle(input.map { it.toMutableList() }.toMutableList(), cells, null)
    }

    fun shuffle(): List<List<String>> = newBoard()

    /**
     * Same responsibilities as the classic C example's checkMatch(), but
     * returns every cell participating in a horizontal or vertical run.
     */
    fun findMatches(input: List<List<String>>): Set<Pair<Int, Int>> {
        if (input.size != SIZE || input.any { it.size != SIZE }) return emptySet()
        return findRuns(input).cells
    }

    /** True when the board already contains a run of three or more. */
    fun checkMatch(input: List<List<String>>): Boolean = findMatches(input).isNotEmpty()

    /**
     * A game is not over merely because no match is currently visible.
     * It is playable while at least one adjacent swap can create a match
     * (or activate a special tile).
     */
    fun hasAvailableMove(input: List<List<String>>): Boolean {
        if (input.size != SIZE || input.any { it.size != SIZE }) return false
        return hasMove(input)
    }

    fun isAdjacent(r1: Int, c1: Int, r2: Int, c2: Int): Boolean =
        kotlin.math.abs(r1 - r2) + kotlin.math.abs(c1 - c2) == 1

    fun findHint(input: List<List<String>>): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        for (r in 0 until SIZE) for (c in 0 until SIZE) {
            val candidates = listOf(Pair(r, c + 1), Pair(r + 1, c))
            for (next in candidates) {
                val nr = next.first; val nc = next.second
                if (nr !in 0 until SIZE || nc !in 0 until SIZE) continue
                val copy = input.map { it.toMutableList() }.toMutableList()
                val temp = copy[r][c]; copy[r][c] = copy[nr][nc]; copy[nr][nc] = temp
                if (findRuns(copy).cells.isNotEmpty() || special(input[r][c]).isNotEmpty() || special(input[nr][nc]).isNotEmpty() || input[r][c] == "🌈" || input[nr][nc] == "🌈") return Pair(Pair(r,c), Pair(nr,nc))
            }
        }
        return null
    }

    private data class Runs(
        val cells: Set<Pair<Int, Int>>,
        val horizontal: Map<Pair<Int, Int>, Int>,
        val vertical: Map<Pair<Int, Int>, Int>
    )

    private fun findRuns(b: List<List<String>>): Runs {
        val cells = mutableSetOf<Pair<Int, Int>>()
        val h = mutableMapOf<Pair<Int, Int>, Int>()
        val v = mutableMapOf<Pair<Int, Int>, Int>()
        for (r in 0 until SIZE) {
            var c = 0
            while (c < SIZE) {
                val g = color(b[r][c]); var end = c + 1
                while (end < SIZE && g != "🌈" && color(b[r][end]) == g) end++
                if (g != "🌈" && end - c >= 3) for (x in c until end) { cells.add(r to x); h[r to x] = end - c }
                c = end
            }
        }
        for (c in 0 until SIZE) {
            var r = 0
            while (r < SIZE) {
                val g = color(b[r][c]); var end = r + 1
                while (end < SIZE && g != "🌈" && color(b[end][c]) == g) end++
                if (g != "🌈" && end - r >= 3) for (x in r until end) { cells.add(x to c); v[x to c] = end - r }
                r = end
            }
        }
        return Runs(cells, h, v)
    }

    private fun chooseSpecial(runs: Runs, at: Pair<Int, Int>, board: List<List<String>>): String? {
        val horizontal = runs.horizontal[at] ?: 0
        val vertical = runs.vertical[at] ?: 0
        return when {
            runs.horizontal.values.any { it >= 5 } || runs.vertical.values.any { it >= 5 } -> "🌈"
            runs.horizontal.keys.any { p -> (runs.horizontal[p] ?: 0) >= 3 && (runs.vertical[p] ?: 0) >= 3 } -> colorForSpecial(board[at.first][at.second], "B")
            horizontal == 4 -> colorForSpecial(board[at.first][at.second], "H")
            vertical == 4 -> colorForSpecial(board[at.first][at.second], "V")
            else -> null
        }
    }

    private fun colorForSpecial(tile: String, kind: String) = "${color(tile)}~$kind"

    private fun settle(
        board: MutableList<MutableList<String>>,
        initial: Set<Pair<Int, Int>>,
        preserve: Pair<Int, Int>?,
        created: String? = null
    ): Result {
        var total = 0
        var removedTotal = 0
        var cascade = 1
        var pending = initial.toMutableSet()
        var specialCreated: String? = null
        val collected = mutableMapOf<String, Int>()
        val animationFrames = mutableListOf<List<List<String>>>()
        while (pending.isNotEmpty() && cascade <= 30) {
            // Preserve a newly-created special at the swap destination.
            if (preserve != null && cascade == 1 && created != null) {
                pending.remove(preserve)
                board[preserve.first][preserve.second] = created
                specialCreated = created
            }
            val expanded = expandSpecials(board, pending)
            total += expanded.size * 100 * cascade
            removedTotal += expanded.size
            for ((r,c) in expanded) {
                val gemColor = color(board[r][c])
                if (gemColor != "🌈") collected[gemColor] = (collected[gemColor] ?: 0) + 1
            }
            val flashFrame = board.mapIndexed { r, row -> row.mapIndexed { c, gem -> if ((r to c) in expanded) "✨" else gem } }
            animationFrames.add(flashFrame)
            val clearedFrame = board.mapIndexed { r, row -> row.mapIndexed { c, gem -> if ((r to c) in expanded) "" else gem } }
            animationFrames.add(clearedFrame)
            for (c in 0 until SIZE) {
                val survivors = (0 until SIZE).map { board[it][c] }
                    .filterIndexed { index, _ -> (index to c) !in expanded }
                val fill = List(SIZE - survivors.size) { colors.random() }
                val column = fill + survivors
                for (r in 0 until SIZE) board[r][c] = column[r]
            }
            animationFrames.add(board.map { it.toList() })
            pending = findRuns(board).cells.toMutableSet()
            cascade++
        }
        if (!hasMove(board)) {
            val fresh = newBoard()
            for (r in 0 until SIZE) for (c in 0 until SIZE) board[r][c] = fresh[r][c]
        }
        return Result(board.map { it.toList() }, total, removedTotal, cascade - 1, specialCreated, collected = collected, animationFrames = animationFrames)
    }

    private fun expandSpecials(board: List<List<String>>, cells: Set<Pair<Int, Int>>): Set<Pair<Int, Int>> {
        val out = cells.toMutableSet()
        val queue = cells.toMutableList()
        while (queue.isNotEmpty()) {
            val (r, c) = queue.removeAt(queue.lastIndex)
            val kind = special(board[r][c])
            val extra = when (kind) {
                "H" -> (0 until SIZE).map { r to it }
                "V" -> (0 until SIZE).map { it to c }
                "B" -> (maxOf(0, r - 1)..minOf(SIZE - 1, r + 1)).flatMap { rr ->
                    (maxOf(0, c - 1)..minOf(SIZE - 1, c + 1)).map { cc -> rr to cc }
                }
                else -> emptyList()
            }
            for (p in extra) if (out.add(p) && special(board[p.first][p.second]).isNotEmpty()) queue.add(p)
        }
        return out
    }

    private fun hasMove(b: List<List<String>>): Boolean {
        for (r in 0 until SIZE) for (c in 0 until SIZE) {
            if (c < SIZE - 1) {
                val copy = b.map { it.toMutableList() }.toMutableList()
                val t = copy[r][c]; copy[r][c] = copy[r][c + 1]; copy[r][c + 1] = t
                if (findRuns(copy).cells.isNotEmpty() || special(t).isNotEmpty() || special(copy[r][c]).isNotEmpty()) return true
            }
            if (r < SIZE - 1) {
                val copy = b.map { it.toMutableList() }.toMutableList()
                val t = copy[r][c]; copy[r][c] = copy[r + 1][c]; copy[r + 1][c] = t
                if (findRuns(copy).cells.isNotEmpty() || special(t).isNotEmpty() || special(copy[r][c]).isNotEmpty()) return true
            }
        }
        return false
    }
}
