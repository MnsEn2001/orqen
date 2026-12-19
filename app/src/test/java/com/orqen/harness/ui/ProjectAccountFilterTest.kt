package com.orqen.harness.ui

import com.orqen.harness.model.Project
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectAccountFilterTest {
    private fun project(id: String, name: String, updated: Long) =
        Project(id = id, name = name, description = "", language = "", updatedAtMillis = updated)

    @Test
    fun countsSavedAndPreviouslyBoundAccountsSeparatelyFromUnassignedProjects() {
        val first = project("first", "Zeta", 20)
        val second = project("second", "Alpha", 10)
        val third = project("third", "Beta", 30)
        val filter = ProjectAccountFilter(
            listOf(first, second, third),
            mapOf("first" to "First-User", "second" to "LEFT"),
            listOf("first-user", "second-user", "FIRST-USER"),
        )
        assertEquals(3, filter.allCount)
        assertEquals(mapOf("first-user" to 1, "second-user" to 0, "LEFT" to 1, null to 1),
            filter.buckets.associate { it.login to it.count })
        assertEquals(listOf(first), filter.visible("first-user", ProjectAccountFilter.Order.RECENT))
        assertEquals(listOf(third), filter.visible(filter.buckets.single { it.login == null }.key,
            ProjectAccountFilter.Order.RECENT))
    }

    @Test
    fun latestOldestAndNameUseTheSameFilter() {
        val first = project("first", "Zeta", 20)
        val second = project("second", "Alpha", 10)
        val third = project("third", "Beta", 30)
        val filter = ProjectAccountFilter(listOf(first, second, third), mapOf("first" to "owner", "second" to "OWNER"), emptyList())
        assertEquals(listOf(third, first, second), filter.visible(null, ProjectAccountFilter.Order.RECENT))
        assertEquals(listOf(second, first), filter.visible("owner", ProjectAccountFilter.Order.OLDEST))
        assertEquals(listOf(second, third, first), filter.visible(null, ProjectAccountFilter.Order.NAME))
    }
}
