package com.example.data.local.db

import com.example.domain.model.ActionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSerializationTest {

    @Test
    fun `action items round trip`() {
        val items = listOf(
            ActionItem(id = "a1", title = "Ship sync", isCompleted = true, dueDate = "2026-01-01"),
            ActionItem(id = "a2", title = "Write tests", isCompleted = false)
        )

        val decoded = NoteSerialization.decodeActionItems(
            NoteSerialization.encodeActionItems(items)
        )

        assertEquals(items, decoded)
    }

    @Test
    fun `takeaways round trip`() {
        val takeaways = listOf("One", "Two", "Three")
        assertEquals(
            takeaways,
            NoteSerialization.decodeTakeaways(NoteSerialization.encodeTakeaways(takeaways))
        )
    }

    @Test
    fun `malformed json degrades to empty lists`() {
        assertTrue(NoteSerialization.decodeActionItems("not json").isEmpty())
        assertTrue(NoteSerialization.decodeTakeaways("{").isEmpty())
        assertTrue(NoteSerialization.decodeActionItems("").isEmpty())
    }
}
