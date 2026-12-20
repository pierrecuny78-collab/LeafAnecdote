package com.leafvibe.leafanecdote
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
    @Test fun catalogue() {
        assertEquals(120, BUILTIN_ANECDOTES.size)
        assertEquals(12, BUILTIN_ANECDOTES.map { it.category }.distinct().size)
        assertTrue(BUILTIN_ANECDOTES.all { it.title.isNotBlank() && it.detail.length > 40 })
        assertEquals(BUILTIN_ANECDOTES.size, BUILTIN_ANECDOTES.map { it.title }.distinct().size)
    }
    @Test fun categoriesPersonnelles() {
        assertEquals(listOf("Anecdote", "Histoire drôle", "Mystère", "Horreur", "Découverte"), PERSONAL_CATEGORIES)
    }
}
