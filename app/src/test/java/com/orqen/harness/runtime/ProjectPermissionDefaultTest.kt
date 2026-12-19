package com.orqen.harness.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectPermissionDefaultTest {
    @Test fun noMigrationFromInvalidPermissionOrChangeToDefault() {
        assertEquals(RuntimePermissionMode.mode, RuntimePermissionMode.projectMode(null))
        assertEquals(RuntimePermissionMode.mode, RuntimePermissionMode.projectMode("unrecognized"))
        PermissionMode.entries.forEach { assertEquals(it, RuntimePermissionMode.projectMode(it.id)) }
    }
}
