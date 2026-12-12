package com.gemquest.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Match3EngineTest {
    @Test
    fun generatedBoardHasEightByEightAndLegalMove() {
        val board = Match3Engine.newBoard()
        assertEquals(8, board.size)
        assertTrue(board.all { it.size == 8 })
        assertTrue(board.flatten().all { it.isNotBlank() })
        assertNotNull(Match3Engine.findHint(board))
    }

    @Test
    fun nonAdjacentSwapIsRejectedWithoutChangingBoard() {
        val board = Match3Engine.newBoard()
        val result = Match3Engine.swap(board, 0, 0, 2, 2)
        assertFalse(result.valid)
        assertEquals(board, result.board)
        assertEquals(0, result.points)
    }

    @Test
    fun matchingSwapResolvesBoardAndAwardsPoints() {
        val colors = listOf("💎", "🔥", "💧", "🌿", "⚡", "🔮")
        val mutable = MutableList(8) { r ->
            MutableList(8) { c -> colors[(r * 3 + c * 2) % colors.size] }
        }
        mutable[0][0] = "💎"
        mutable[0][1] = "🔥"
        mutable[0][2] = "💎"
        mutable[1][1] = "💎"

        val result = Match3Engine.swap(mutable, 0, 1, 1, 1)

        assertTrue(result.valid)
        assertTrue(result.points > 0)
        assertTrue(result.removed >= 3)
        assertEquals(8, result.board.size)
        assertTrue(result.board.all { row -> row.size == 8 && row.all { it.isNotBlank() } })
        assertTrue(result.animationFrames.isNotEmpty())
    }
}
