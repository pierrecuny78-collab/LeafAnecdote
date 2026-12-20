package com.leafvibe.leafanecdote
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
    @Test fun catalogue() {
        assertEquals(192, BUILTIN_ANECDOTES.size)
        assertEquals(18, BUILTIN_ANECDOTES.map { it.category }.distinct().size)
        assertTrue(BUILTIN_ANECDOTES.all { it.title.isNotBlank() && it.detail.length > 40 })
        assertEquals(BUILTIN_ANECDOTES.size, BUILTIN_ANECDOTES.map { it.title }.distinct().size)
        for (cat in listOf("Musique", "Cinéma", "Nourriture", "Technologie", "Nature", "Transports"))
            assertEquals(8, BUILTIN_ANECDOTES.count { it.category == cat })
    }
    @Test fun categoriesPersonnelles() {
        assertEquals(listOf("Anecdote", "Histoire drôle", "Mystère", "Horreur", "Découverte"), PERSONAL_CATEGORIES)
    }
    @Test fun rechercheSansAccents() {
        assertTrue(matchesQuery("Géographie de la forêt", "geographie foret"))
        assertFalse(matchesQuery("Histoire", "musique"))
    }
}
