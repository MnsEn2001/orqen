package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Test

class GitHubAccountsTest {
    @Test fun loginLabelsMigrateTheExistingAccountAndDeduplicate() {
        assertEquals(listOf("First", "second"), GitHubAccounts.labels("first\nsecond\n--user\nbad/label\n\n", "First"))
        assertFalse(GitHubAccounts.valid("ghp_placeholder"))
        assertFalse(GitHubAccounts.valid("a".repeat(40)))
    }

    @Test fun switchIsExplicitAndVerifiedAgainstTheAuthenticatedIdentity() {
        var called = 0
        val login = GitHubAccounts.activate("Second", {
            assertEquals(listOf("auth", "switch", "--hostname", "github.com", "--user", "Second"), it)
            called++
            true
        }, { "second" }, { it })
        assertEquals("second", login)
        assertEquals(1, called)
        assertNull(GitHubAccounts.activate("Second", { true }, { "First" }, { it }))
        assertNull(GitHubAccounts.activate("Second", { false }, { error("Do not verify failed switch") }, { _: String -> "" }))
    }

    @Test fun existingProjectDoesNotInheritTheOtherAccount() {
        assertTrue(GitHubAccounts.allowsProject("first", "First"))
        assertFalse(GitHubAccounts.allowsProject("first", "second"))
        assertFalse(GitHubAccounts.allowsProject("first", null))
        assertTrue(GitHubAccounts.allowsProject(null, "second"))
    }
}
