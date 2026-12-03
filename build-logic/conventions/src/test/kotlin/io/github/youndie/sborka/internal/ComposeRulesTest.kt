package io.github.youndie.sborka.internal

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The selection, held to its shape.
 *
 * ktlint accepts an `.editorconfig` property that names no rule without a word, so a misspelt key
 * here is a rule that silently does not run. That the keys name REAL rules is the stand's to prove
 * (`stand/compose-lib` suppresses one by id, and ktlint refuses an id it has not loaded); what is
 * provable without ktlint is that the set is off before anything is on, and that nothing is on twice.
 */
class ComposeRulesTest {
    private val properties = ComposeRules.editorconfig()

    @Test
    fun `the rule set is switched off as a set`() {
        // Without this line the list below adds nothing: every rule of the set is on by default,
        // and a rule a version bump brings in would be on in fifteen repositories the same day.
        assertEquals("disabled", properties["ktlint_compose"])
    }

    @Test
    fun `every other property switches one named rule on`() {
        val rules = properties - "ktlint_compose"
        assertEquals(ComposeRules.enabled.map { "ktlint_compose_$it" }.toSet(), rules.keys)
        assertTrue(rules.values.all { it == "enabled" }, "a rule is listed and not enabled: $rules")
    }

    @Test
    fun `no rule is listed twice, and none carries the rule set's prefix`() {
        assertEquals(ComposeRules.enabled.size, ComposeRules.enabled.toSet().size)
        // `ktlint_compose_compose:…` is what a pasted rule id produces, and ktlint would ignore it.
        assertTrue(ComposeRules.enabled.none { ":" in it }, "an id with a prefix: ${ComposeRules.enabled}")
    }
}
