package com.jonkryl.binarygarden.core

import org.json.JSONArray
import org.json.JSONObject

data class Move(val index: Int, val before: Int, val after: Int, val notesBefore: Int = 0, val notesAfter: Int = 0)

class GameState(
    val puzzle: Puzzle,
    val daily: Boolean = false,
    val day: String = "",
    val cells: MutableList<Int> = puzzle.clues.toMutableList(),
    val history: MutableList<Move> = mutableListOf(),
    var won: Boolean = false,
    var hints: Int = 0,
    var moves: Int = 0,
    private val noteMasks: MutableList<Int> = MutableList(cells.size) { 0 },
) {
    fun set(index: Int, value: Int): Boolean {
        if (!editable(index) || value !in -1..1 || cells[index] == value) return false
        record(Move(index, cells[index], value, notesBefore = noteMasks[index]))
        moves++
        return true
    }

    fun cycle(index: Int): Boolean = index in cells.indices && set(index, when (cells[index]) {
        -1 -> 0
        0 -> 1
        else -> -1
    })

    fun notesAt(index: Int): List<Int> {
        val mask = noteMasks.getOrNull(index) ?: return emptyList()
        return (0..1).filter { (mask and (1 shl it)) != 0 }
    }

    fun toggleNote(index: Int, value: Int): Boolean {
        if (!editable(index) || cells[index] != -1 || value !in 0..1) return false
        val previous = noteMasks[index]
        record(Move(index, -1, -1, previous, previous xor (1 shl value)))
        return true
    }

    fun undo(): Boolean {
        if (history.isEmpty()) return false
        val last = history.removeAt(history.lastIndex)
        cells[last.index] = last.before
        noteMasks[last.index] = last.notesBefore
        won = false
        return true
    }

    fun solved(): Boolean = cells == puzzle.solution
    fun wrong(): List<Int> = cells.indices.filter { cells[it] != -1 && cells[it] != puzzle.solution[it] }

    private fun editable(index: Int): Boolean = !won && index in cells.indices && puzzle.clues[index] < 0

    private fun record(move: Move) {
        history.add(move)
        if (history.size > HISTORY_LIMIT) history.removeAt(0)
        cells[move.index] = move.after
        noteMasks[move.index] = move.notesAfter
    }

    fun encode(): String = JSONObject().put("v", 1).put("n", puzzle.size).put("seed", puzzle.seed)
        .put("clues", JSONArray(puzzle.clues)).put("solution", JSONArray(puzzle.solution)).put("cells", JSONArray(cells))
        .apply { if (noteMasks.any { it != 0 }) put("notes", JSONArray(noteMasks)) }
        .put("history", JSONArray(history.map { move ->
            val fields = JSONArray(listOf(move.index, move.before, move.after))
            if (move.notesBefore != 0 || move.notesAfter != 0) fields.put(move.notesBefore).put(move.notesAfter)
            fields
        }))
        .put("won", won).put("hints", hints).put("moves", moves).put("daily", daily).put("day", day).toString()

    companion object {
        private const val HISTORY_LIMIT = 1000

        fun decode(text: String): GameState? = try {
            require(text.length <= 100_000)
            val json = JSONObject(text)
            require(json.getInt("v") == 1)
            fun ints(key: String): List<Int> {
                val array = json.getJSONArray(key)
                return (0 until array.length()).map { array.getInt(it) }
            }
            val puzzle = Puzzle(json.getInt("n"), json.getLong("seed"), ints("clues"), ints("solution"))
            val cells = ints("cells")
            require(cells.size == puzzle.clues.size && cells.all { it in -1..1 })
            require(cells.indices.all { puzzle.clues[it] == -1 || puzzle.clues[it] == cells[it] })
            val notes = if (json.has("notes")) ints("notes") else List(cells.size) { 0 }
            require(notes.size == cells.size && notes.indices.all { validPair(cells[it], notes[it]) })
            val history = json.getJSONArray("history")
            require(history.length() <= HISTORY_LIMIT)
            val moves = (0 until history.length()).map { i ->
                val fields = history.getJSONArray(i)
                require(fields.length() == 3 || fields.length() == 5)
                val withNotes = fields.length() == 5
                val move = Move(fields.getInt(0), fields.getInt(1), fields.getInt(2),
                    if (withNotes) fields.getInt(3) else 0, if (withNotes) fields.getInt(4) else 0)
                require(move.index in cells.indices && puzzle.clues[move.index] == -1)
                require(validPair(move.before, move.notesBefore) && validPair(move.after, move.notesAfter))
                move
            }
            val state = GameState(puzzle, json.getBoolean("daily"), json.getString("day"), cells.toMutableList(),
                moves.toMutableList(), json.getBoolean("won"), json.getInt("hints"), json.getInt("moves"), notes.toMutableList())
            require(state.hints >= 0 && state.moves >= 0 && (!state.won || state.solved()))
            // Validate both the entered values and pencil marks at every supported undo step.
            val rewindCells = cells.toMutableList()
            val rewindNotes = notes.toMutableList()
            for (move in moves.asReversed()) {
                require(rewindCells[move.index] == move.after && rewindNotes[move.index] == move.notesAfter)
                rewindCells[move.index] = move.before
                rewindNotes[move.index] = move.notesBefore
            }
            state
        } catch (_: Exception) { null }

        private fun validPair(value: Int, mask: Int): Boolean =
            value in -1..1 && mask in 0..3 && (value == -1 || mask == 0)
    }
}
