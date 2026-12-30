package com.jonkryl.binarygarden.core

import org.junit.Assert.*
import org.junit.Test

class RuleViolationsTest {
    @Test fun liveCheckPrefersTheLocalTripleAndIgnoresUnrelatedRows() {
        val board = MutableList(36) { -1 }
        for (i in listOf(0, 1, 2, 12, 13, 14, 17)) board[i] = 0
        assertEquals(setOf(12, 13, 14), BinaryRules.conflictAt(board, 6, 14)?.indices)
        assertEquals(ViolationKind.BALANCE, BinaryRules.conflictAt(board, 6, 17)?.kind)
        board[14] = 1
        assertNull(BinaryRules.conflictAt(board, 6, 14))
        assertNull(BinaryRules.conflictAt(board, 6, -1))
        assertNull(BinaryRules.conflictAt(board, 6, 35))
    }

    @Test
    fun tripleHighlightsExactlyThreeAssignedCellsAndWorksInColumns() {
        val board = MutableList(36) { -1 }
        for (index in listOf(14, 15, 16)) board[index] = 0
        val expected = RuleViolation(ViolationKind.TRIPLE, true, listOf(2), setOf(14, 15, 16))
        assertEquals(listOf(expected), BinaryRules.violations(board, 6))
        val columns = transpose(board, 6)
        assertEquals(
            listOf(RuleViolation(ViolationKind.TRIPLE, false, listOf(2), setOf(14, 20, 26))),
            BinaryRules.violations(columns, 6, ViolationKind.TRIPLE),
        )
        assertFalse(BinaryRules.valid(board, 6))
    }

    @Test
    fun balanceHighlightsOnlyTheOverrepresentedDigitInATargetedLine() {
        val board = MutableList(64) { -1 }
        val excess = setOf(40, 41, 43, 45, 47)
        for (index in excess) board[index] = 1
        board[42] = 0
        assertEquals(
            listOf(RuleViolation(ViolationKind.BALANCE, true, listOf(5), excess)),
            BinaryRules.violations(board, 8, ViolationKind.BALANCE),
        )
        assertTrue(BinaryRules.violations(board, 8, ViolationKind.TRIPLE).isEmpty())
        assertFalse(BinaryRules.valid(board, 8))
    }

    @Test
    fun duplicatesHighlightOnlyTheIdenticalCompleteLinesNotAPartialLookalike() {
        val board = MutableList(64) { -1 }
        val values = listOf(0, 1, 0, 1, 1, 0, 0, 1)
        for (offset in values.indices) {
            board[16 + offset] = values[offset]
            board[48 + offset] = values[offset]
            if (offset < values.lastIndex) board[56 + offset] = values[offset]
        }
        val expected = RuleViolation(ViolationKind.DUPLICATE, true, listOf(2, 6), ((16..23) + (48..55)).toSet())
        assertEquals(listOf(expected), BinaryRules.violations(board, 8, ViolationKind.DUPLICATE))
        assertEquals(expected.indices.size, BinaryRules.violations(transpose(board, 8), 8, ViolationKind.DUPLICATE).single().indices.size)
        assertFalse(BinaryRules.valid(board, 8))
    }

    private fun transpose(board: List<Int>, n: Int): List<Int> =
        List(board.size) { index -> board[(index % n) * n + index / n] }
}
