package com.jonkryl.binarygarden.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ProgressFeaturesTest {
    @Test
    fun pencilActionsPersistAndUndoWithoutPlacingValuesOrCountingMoves() {
        val game = GameState(PuzzleGenerator.generate(6, 8))
        val empty = game.cells.indexOf(-1)
        val initial = game.cells.toList()
        assertTrue(game.toggleNote(empty, 1))
        assertTrue(game.toggleNote(empty, 0))
        assertEquals(listOf(0, 1), game.notesAt(empty))
        assertEquals(initial, game.cells)
        assertEquals(0, game.moves)
        assertTrue(game.wrong().isEmpty())
        assertTrue(BinaryRules.violations(game.cells, game.puzzle.size).isEmpty())

        val reopened = GameState.decode(game.encode())!!
        assertEquals(listOf(0, 1), reopened.notesAt(empty))
        assertTrue(reopened.undo())
        assertEquals(listOf(1), reopened.notesAt(empty))
        assertTrue(reopened.toggleNote(empty, 1))
        assertTrue(reopened.notesAt(empty).isEmpty())
        val reopenedAgain = GameState.decode(reopened.encode())!!
        assertTrue(reopenedAgain.undo())
        assertEquals(listOf(1), reopenedAgain.notesAt(empty))
        assertEquals(initial, reopenedAgain.cells)
        assertEquals(0, reopenedAgain.moves)
    }

    @Test
    fun placingADigitClearsNotesAndUndoRestoresNotesFromTheSameCell() {
        val game = GameState(PuzzleGenerator.generate(6, 17))
        val empty = game.cells.indexOf(-1)
        val clue = game.puzzle.clues.indexOfFirst { it >= 0 }
        assertFalse(game.toggleNote(clue, 0))
        assertFalse(game.toggleNote(-1, 0))
        assertFalse(game.toggleNote(empty, 2))
        assertTrue(game.toggleNote(empty, 1))
        val digit = game.puzzle.solution[empty]
        assertTrue(game.set(empty, digit))
        assertFalse(game.toggleNote(empty, digit))
        assertTrue(game.notesAt(empty).isEmpty())
        val state = GameState.decode(game.encode())!!
        assertEquals(digit, state.cells[empty])
        assertEquals(1, state.moves)
        assertTrue(state.undo())
        assertEquals(-1, state.cells[empty])
        assertEquals(listOf(1), state.notesAt(empty))
        assertTrue(state.undo())
        assertTrue(state.notesAt(empty).isEmpty())
    }

    @Test
    fun unchangedLegacyMoveArraysLoadAndDamagedNoteHistoriesAreRejected() {
        val game = GameState(PuzzleGenerator.generate(6, 3))
        val empty = game.cells.indexOf(-1)
        val clue = game.puzzle.clues.indexOfFirst { it >= 0 }
        assertTrue(game.cycle(empty))
        val legacy = JSONObject(game.encode())
        assertFalse(legacy.has("notes"))
        assertEquals(3, legacy.getJSONArray("history").getJSONArray(0).length())
        val migrated = GameState.decode(legacy.toString())!!
        assertEquals(game.cells, migrated.cells)
        assertTrue(migrated.undo())
        assertEquals(-1, migrated.cells[empty])
        assertTrue(migrated.toggleNote(empty, 0))
        val encoded = JSONObject(migrated.encode())
        encoded.getJSONArray("notes").put(clue, 1)
        assertNull(GameState.decode(encoded.toString()))
        encoded.getJSONArray("notes").put(clue, 0)
        encoded.getJSONArray("history").getJSONArray(0).put(4, 2)
        assertNull(GameState.decode(encoded.toString()))
    }

    @Test
    fun dailyDatesFollowSevenCalendarDaysAcrossUtcMidnightAndLeapDay() {
        val beforeMidnight = Instant.parse("2024-02-29T23:59:59.999Z").toEpochMilli()
        val midnight = beforeMidnight + 1
        assertEquals("2024-02-29", DailyArchive.today(beforeMidnight))
        assertEquals("2024-03-01", DailyArchive.today(midnight))
        assertEquals(listOf("2024-03-01", "2024-02-29", "2024-02-28", "2024-02-27", "2024-02-26", "2024-02-25", "2024-02-24"),
            DailyArchive.recentDays(midnight))
        assertThrows(IllegalArgumentException::class.java) { DailyArchive.seed("2026-02-29") }
        assertThrows(IllegalArgumentException::class.java) { DailyArchive.seed("2026-2-9") }
    }

    @Test
    fun previousDailyUsesTheLegacyBoardAndOwnSaveWithoutTouchingToday() {
        val today = "2026-12-02"
        val yesterday = "2026-12-01"
        val legacyToday = GameState(PuzzleGenerator.generate(8, 20261202), true, today).apply {
            set(cells.indexOf(-1), 1)
        }
        val earlier = DailyArchive.newGame(yesterday)
        assertEquals(PuzzleGenerator.generate(8, 20261201), earlier.puzzle)
        assertEquals(earlier.puzzle, DailyArchive.newGame(yesterday).puzzle)
        assertFalse(legacyToday.puzzle.clues == earlier.puzzle.clues)
        val index = earlier.cells.indexOf(-1)
        earlier.toggleNote(index, 0)
        val storage = mutableMapOf("game_daily" to legacyToday.encode())
        assertNull(DailyArchive.load(yesterday, null, storage["game_daily"]))
        storage[DailyArchive.gameKey(yesterday)] = earlier.encode()
        val restoredEarlier = DailyArchive.load(yesterday, storage[DailyArchive.gameKey(yesterday)], storage["game_daily"])!!
        assertEquals(listOf(0), restoredEarlier.notesAt(index))
        assertEquals(earlier.encode(), restoredEarlier.encode())
        assertEquals(legacyToday.encode(), DailyArchive.load(today, storage[DailyArchive.gameKey(today)], storage["game_daily"])!!.encode())
        assertNotEquals(DailyArchive.gameKey(today), DailyArchive.gameKey(yesterday))
    }

    @Test
    fun dailyCompletionKeyMatchesExistingDeduplicationAndIsStableAfterUndoAndReplay() {
        val day = "2026-12-01"
        val game = DailyArchive.newGame(day)
        for (index in game.cells.indices) if (game.cells[index] < 0) game.set(index, game.puzzle.solution[index])
        assertTrue(game.solved())
        game.won = true
        val restored = DailyArchive.load(day, game.encode(), null)!!
        assertTrue(restored.won)
        assertEquals("completed:${game.puzzle.id}", DailyArchive.completionKey(day))
        assertTrue(restored.undo())
        val repaired = restored.cells.indexOf(-1)
        assertTrue(restored.set(repaired, restored.puzzle.solution[repaired]))
        assertEquals("completed:${restored.puzzle.id}", DailyArchive.completionKey(restored.day))
        assertNotEquals(DailyArchive.completionKey(day), DailyArchive.completionKey("2026-12-02"))
        val mismatched = GameState(PuzzleGenerator.generate(8, 20261202), true, day)
        assertNull(DailyArchive.load(day, mismatched.encode(), null))
    }
}
