package com.orqen.harness.cloud

/** Local login labels only. GitHub CLI owns and resolves every credential. */
internal object GitHubAccounts {
    private val validLogin = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})")

    fun valid(login: String) = validLogin.matches(login)
    fun labels(saved: String, active: String?): List<String> =
        (listOfNotNull(active) + saved.lineSequence().take(64))
            .filter(::valid).distinctBy { it.lowercase(java.util.Locale.ROOT) }.take(64)

    fun switchArguments(login: String): List<String> {
        require(valid(login))
        return listOf("auth", "switch", "--hostname", "github.com", "--user", login)
    }

    fun matches(expected: String?, actual: String?): Boolean =
        expected != null && actual != null && valid(expected) && expected.equals(actual, ignoreCase = true)

    fun allowsProject(pinned: String?, selected: String?): Boolean =
        pinned == null || matches(pinned, selected)
    /** Return only an identity verified by the caller's REST /user lookup, not CLI stdout. */
    fun <T> activate(
        login: String, run: (List<String>) -> Boolean, current: () -> T, username: (T) -> String,
    ): T? {
        if (!valid(login) || !run(switchArguments(login))) return null
        return current().takeIf { matches(login, username(it)) }
    }
}
