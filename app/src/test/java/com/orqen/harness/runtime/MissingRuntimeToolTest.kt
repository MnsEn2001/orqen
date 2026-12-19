package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class MissingRuntimeToolTest {
    @Test fun recognisesActualPythonMissingDiagnostics() {
        assertTrue(MissingRuntimeTool.needsPython("Bash", "/bin/bash: line 1: python3: command not found"))
        assertTrue(MissingRuntimeTool.needsPython("shell", "sh: 1: python: not found"))
        assertFalse(MissingRuntimeTool.needsPython("Read", "bash: python3: command not found"))
        assertFalse(MissingRuntimeTool.needsPython("Bash", "The docs mention python3: command not found"))
        assertFalse(MissingRuntimeTool.needsPython("Bash", "/bin/bash: line 1: node: command not found"))
        assertFalse(MissingRuntimeTool.needsPython("Bash", "ModuleNotFoundError: No module named python"))
    }
}
