package com.jonkryl.binarygarden

import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import com.jonkryl.binarygarden.core.BinaryRules
import com.jonkryl.binarygarden.core.DailyArchive
import com.jonkryl.binarygarden.core.GameState
import com.jonkryl.binarygarden.core.PuzzleGenerator
import com.jonkryl.binarygarden.core.ViolationKind
import org.hamcrest.CoreMatchers.anything
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BacklogJourneysTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs get() = context.getSharedPreferences("garden", 0)

    @Before
    fun resetDebugFixtures() {
        assertTrue(BuildConfig.DEBUG)
        assertEquals("com.jonkryl.binarygarden", context.packageName)
        assertTrue(prefs.edit().clear().commit())
    }

    @Test
    fun freshTutorialExplainsThreeMovesThenOpensAnUnplayedPuzzleAndCanBeReopened() {
        ActivityScenario.launch(MainActivity::class.java).use {
            assertFalse(prefs.getBoolean("tutorial_completed", false))
            assertTutorialVisible()
            onView(withId(R.id.tutorial_value_1)).inRoot(isDialog()).perform(click())
            onView(withId(R.id.tutorial_value_0)).inRoot(isDialog()).perform(click())
            onView(withId(R.id.tutorial_value_0)).inRoot(isDialog()).perform(click())
            val game = awaitGame("game_normal")
            assertTrue(prefs.getBoolean("tutorial_completed", false))
            assertEquals(game.puzzle.clues, game.cells)
            assertEquals(0, game.moves)
            assertEquals(0, game.hints)
            assertNoCompletions()
            onView(withId(R.id.board)).check(matches(isDisplayed()))

            tap(R.id.more)
            onView(withText(R.string.tutorial_title)).inRoot(isDialog()).perform(click())
            assertTutorialVisible()
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click())
            onView(withId(R.id.board)).check(matches(isDisplayed()))
            assertEquals(game.encode(), prefs.getString("game_normal", null))
            assertTrue(prefs.getBoolean("tutorial_completed", false))
            assertNoCompletions()
        }
    }

    @Test
    fun pencilMarksSurviveRecreationAndUndoAndRuleCheckHighlightsOnlyTheTriple() {
        val puzzle = PuzzleGenerator.generate(6, 8).copy(clues = List(36) { -1 })
        val game = GameState(puzzle)
        (0..2).forEach { assertTrue(game.set(it, 0)) }
        val conflict = BinaryRules.violations(game.cells, puzzle.size).single()
        assertEquals(ViolationKind.TRIPLE, conflict.kind)
        assertEquals(setOf(0, 1, 2), conflict.indices)
        assertTrue(prefs.edit().putString("game_normal", game.encode()).commit())

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            tap(R.id.pencil)
            tap(R.id.cell_3)
            onView(withText("0")).inRoot(isDialog()).perform(click())
            onView(withText("1")).inRoot(isDialog()).perform(click())
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())

            val marked = awaitGame("game_normal")
            assertEquals(listOf(0, 1), marked.notesAt(3))
            assertEquals(game.cells, marked.cells)
            scenario.recreate()
            assertEquals(listOf(0, 1), awaitGame("game_normal").notesAt(3))
            scenario.onActivity { activity ->
                val cell = activity.findViewById<TextView>(R.id.cell_3)
                assertTrue(cell.text.contains('0') && cell.text.contains('1'))
            }
            tap(R.id.undo)
            val afterUndo = awaitGame("game_normal")
            assertEquals(listOf(0), afterUndo.notesAt(3))
            assertEquals(game.cells, afterUndo.cells)

            tap(R.id.check)
            onView(withId(R.id.status)).check(matches(withText(R.string.check_triple)))
            scenario.onActivity { activity ->
                val selected = (0 until 36).filter { index ->
                    val id = context.resources.getIdentifier("cell_$index","id",context.packageName)
                    activity.findViewById<View>(id).isSelected
                }
                assertEquals(listOf(0, 1, 2), selected)
            }
            assertEquals(afterUndo.encode(), awaitGame("game_normal").encode())
            assertNoCompletions()
        }
    }

    @Test
    fun yesterdayReopensWithTheSamePuzzleAndCountsOnlyOnceWithoutChangingToday() {
        val (today, yesterday) = DailyArchive.recentDays()
        val normal = GameState(PuzzleGenerator.generate(6, 8))
        val todayGame = DailyArchive.newGame(today)
        val yesterdayGame = DailyArchive.newGame(yesterday)
        val lastCell = yesterdayGame.cells.indices.first {
            yesterdayGame.puzzle.clues[it] == -1 && yesterdayGame.puzzle.solution[it] == 0
        }
        yesterdayGame.cells.indices.filter { it != lastCell && yesterdayGame.cells[it] == -1 }.forEach {
            assertTrue(yesterdayGame.set(it, yesterdayGame.puzzle.solution[it]))
        }
        val todayKey = DailyArchive.gameKey(today)
        val yesterdayKey = DailyArchive.gameKey(yesterday)
        assertTrue(prefs.edit().putString("game_normal", normal.encode())
            .putString(todayKey, todayGame.encode()).putString(yesterdayKey, yesterdayGame.encode()).commit())

        ActivityScenario.launch(MainActivity::class.java).use {
            openYesterday(yesterday)
            assertEquals(yesterdayGame.encode(), awaitGame(yesterdayKey).encode())
            val id = context.resources.getIdentifier("cell_$lastCell","id",context.packageName)
            tap(id)
            onView(withText(R.string.won)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            val solved = awaitGame(yesterdayKey)
            assertEquals(yesterdayGame.puzzle, solved.puzzle)
            assertTrue(solved.won)
            assertTrue(prefs.getBoolean(DailyArchive.completionKey(yesterday), false))

            openYesterday(yesterday)
            assertEquals(solved.encode(), awaitGame(yesterdayKey).encode())
            assertEquals(1, prefs.getInt("solved", 0))
            assertEquals(1, prefs.getInt("unassisted", 0))
            assertEquals(todayGame.encode(), awaitGame(todayKey).encode())
            assertEquals(normal.encode(), awaitGame("game_normal").encode())
        }
    }

    private fun assertTutorialVisible() {
        onView(withText(R.string.tutorial_title)).inRoot(isDialog()).check(matches(isDisplayed()))
        onView(withId(R.id.tutorial_value_0)).inRoot(isDialog()).check(matches(isDisplayed()))
        onView(withId(R.id.tutorial_value_1)).inRoot(isDialog()).check(matches(isDisplayed()))
    }

    private fun openYesterday(day: String) {
        tap(R.id.daily_archive)
        onData(anything()).inRoot(isDialog()).atPosition(1).perform(click())
        onView(withId(R.id.mode)).check(matches(withText(context.getString(R.string.daily_mode, day))))
    }

    private fun assertNoCompletions() {
        assertEquals(0, prefs.getInt("solved", 0))
        assertEquals(0, prefs.getInt("unassisted", 0))
    }

    private fun awaitGame(key: String): GameState {
        val deadline = SystemClock.uptimeMillis() + 30_000
        while (SystemClock.uptimeMillis() < deadline) {
            prefs.getString(key, null)?.let(GameState::decode)?.let { return it }
            SystemClock.sleep(100)
        }
        error("No saved puzzle under $key")
    }

    private fun tap(id: Int) = onView(withId(id)).perform(scrollTo(), click())
}
