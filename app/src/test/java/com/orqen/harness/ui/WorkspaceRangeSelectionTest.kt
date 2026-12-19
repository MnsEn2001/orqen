package com.orqen.harness.ui

import org.junit.Assert.*
import org.junit.Test

class WorkspaceRangeSelectionTest {
    @Test fun rangeWorksForwardAndBackwardWhileKeepingPreviousSelections() {
        val select = WorkspaceRangeSelection(listOf("first", "second", "third", "last"), setOf("retained"))
        val expected = setOf("retained", "first", "second", "third")
        assertEquals(expected, select.range("first", "third"))
        assertEquals(expected, select.range("third", "first"))
        assertEquals(setOf("retained", "first", "second"), select.range("first", "second"))
    }

    @Test fun rangeSkipsReservedItemsAndCollapsesSelectedFolderDescendants() {
        val select = WorkspaceRangeSelection(listOf("assets", "assets/icon.png", ".git", "readme.txt"), emptySet())
        assertEquals(setOf("assets", "readme.txt"), select.range("assets", "readme.txt"))
        assertFalse(select.selectable(".git"))
        assertNull(select.range("assets", ".git"))
    }

    @Test fun selectShownKeepsOtherCheckedPathsButNeverSelectsAnUnshownRowByItself() {
        val select = WorkspaceRangeSelection(listOf("assets/a.png", "assets/c.png"), setOf("other/d.txt"))
        assertEquals(setOf("assets/a.png", "assets/c.png", "other/d.txt"), select.allShown())
        assertNull(select.range("assets/a.png", "assets/hidden.png"))
    }

    @Test fun initialFolderSelectionDoesNotDuplicateChildrenDraggedThroughLater() {
        val select = WorkspaceRangeSelection(listOf("folder/sprite", "folder/texture", "other"), setOf("folder"))
        assertEquals(setOf("folder", "other"), select.range("folder/sprite", "other"))
    }
}
