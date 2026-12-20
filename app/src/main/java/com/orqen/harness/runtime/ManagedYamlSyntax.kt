package com.orqen.harness.runtime

import java.io.StringReader
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.error.MarkedYAMLException

/** Parses YAML as syntax nodes; never instantiates custom objects or executes workflow content. */
internal object ManagedYamlSyntax {
    private const val MAX_DOCUMENTS = 16
    private const val MAX_BYTES = 192 * 1024

    fun check(bytes: ByteArray): String {
        if (bytes.size > MAX_BYTES) return "Syntax check unavailable: YAML file exceeds the parser limit."
        return try {
            val input = bytes.decodeToString(throwOnInvalidSequence = true)
            val options = LoaderOptions().apply {
                codePointLimit = MAX_BYTES
                nestingDepthLimit = 40
                maxAliasesForCollections = 20
            }
            val docs = Yaml(SafeConstructor(options)).composeAll(StringReader(input)).iterator()
            var count = 0
            while (docs.hasNext()) {
                if (count >= MAX_DOCUMENTS) return "Syntax check unavailable: too many YAML documents."
                docs.next()
                count++
            }
            "Syntax check passed. YAML structure only; no schema validation, commands, or deployment."
        } catch (failure: MarkedYAMLException) {
            val where = failure.problemMark?.let { " at line ${it.line + 1}, column ${it.column + 1}" }.orEmpty()
            "Syntax check failed$where: invalid or disallowed YAML structure."
        } catch (_: Exception) {
            "Syntax check failed: invalid or disallowed YAML structure."
        }
    }
}
