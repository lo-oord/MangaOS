package com.mangaos.app.core.ui.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules every selection surface depends on, without a device or a screen. */
class SelectionTest {

    @Test
    fun aLongPressSelectsOnlyThePressedItem() {
        val selection = Selection().start("chapter-1")

        assertEquals(setOf("chapter-1"), selection.ids)
        assertTrue(selection.active)
    }

    @Test
    fun tappingASelectedItemRemovesItButKeepsSelectionMode() {
        val selection = Selection().start("chapter-1").toggle("chapter-1")

        assertTrue(selection.ids.isEmpty())
        assertTrue(selection.active)
    }

    @Test
    fun tappingAnotherItemAddsIt() {
        val selection = Selection().start("chapter-1").toggle("chapter-2")

        assertEquals(setOf("chapter-1", "chapter-2"), selection.ids)
        assertEquals(2, selection.count)
    }

    @Test
    fun selectAllKeepsItemsSelectedBefore() {
        val selection = Selection().start("chapter-9").selectAll(listOf("chapter-1", "chapter-2"))

        assertEquals(setOf("chapter-9", "chapter-1", "chapter-2"), selection.ids)
    }

    @Test
    fun replaceAllUsesOnlyTheGivenList() {
        val selection = Selection().start("chapter-9").replaceAll(listOf("chapter-1", "chapter-2"))

        assertEquals(setOf("chapter-1", "chapter-2"), selection.ids)
    }

    @Test
    fun clearingLeavesSelectionMode() {
        val selection = Selection().start("chapter-1").clear()

        assertTrue(selection.ids.isEmpty())
        assertFalse(selection.active)
    }

    @Test
    fun retainDropsItemsThatLeftTheList() {
        val selection = Selection()
            .start("chapter-1")
            .toggle("chapter-2")
            .retain(listOf("chapter-1", "chapter-3"))

        assertEquals(setOf("chapter-1"), selection.ids)
    }

    @Test
    fun allSelectedIsFalseForAnEmptyList() {
        assertFalse(Selection().allSelected(emptyList()))
        assertTrue(Selection().start("a").allSelected(listOf("a")))
        assertFalse(Selection().start("a").allSelected(listOf("a", "b")))
    }

    @Test
    fun targetsFollowTheOrderTheListShows() {
        val selection = Selection().start("b").toggle("a")

        assertEquals(listOf("a", "b"), selection.targets(listOf("a", "b", "c")))
    }
}
