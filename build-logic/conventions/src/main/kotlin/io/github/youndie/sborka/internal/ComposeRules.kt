package io.github.youndie.sborka.internal

/**
 * Which rules of `io.nlopez.compose.rules:ktlint` run, and how ktlint is told.
 *
 * The rule set has 36 rules and is somebody else's: a release of it may add one, and the whole set
 * over this portfolio is 805 findings in 18 repositories
 * (`docs/research/compose-rules-probe/results-2026-12-03.txt`). So the set is switched OFF as a set
 * and the rules below are switched on by name — a rule that arrives with a version bump stays off
 * until somebody has counted it, which is the same reason the formatter's version is pinned.
 *
 * WHAT IS ON IS WHAT MISBEHAVES AT RUN TIME: a callback gone stale inside an effect, state lost when
 * a slot moves, a modifier applied twice. What is off is the shape of an API — names, parameter
 * order, a missing `modifier` — which is a review's business (and in a published kit a breaking
 * change the linter would be demanding), and the two performance rules, which carry no measurement.
 * `docs/conventions.md` has the table, rule by rule, with the count beside each.
 *
 * Here rather than in `lint.gradle.kts` because a function declared in a precompiled script plugin
 * is a member of the script object, and a list a test cannot reach is a list nobody checks for a
 * misspelt id — which ktlint would accept in silence: an override naming no rule is not an error.
 */
internal object ComposeRules {
    const val COORDINATE: String = "io.nlopez.compose.rules:ktlint"

    /** The Compose compiler plugin: the one thing every module with a `@Composable` in it applies. */
    const val COMPILER_PLUGIN: String = "org.jetbrains.kotlin.plugin.compose"

    /** Rule ids without the `compose:` prefix, as the rule set spells them. */
    val enabled: List<String> =
        listOf(
            "content-slot-reused",
            "lambda-param-in-effect",
            "modifier-clickable-order",
            "modifier-not-used-at-root",
            "modifier-reused-check",
            "mutable-params-check",
            "remember-content-missing-check",
            "remember-missing-check",
        )

    /**
     * The `.editorconfig` properties that select [enabled], for `KtlintExtension.additionalEditorconfig`.
     *
     * An override rather than lines in the reference `.editorconfig`: the selection then travels in
     * the same jar as the coordinate it selects from, so there is no repository that has the rule set
     * and not the list — which a repository with `sborka.editorconfig=custom` otherwise would be,
     * with all 36 rules on.
     */
    fun editorconfig(): Map<String, String> =
        buildMap {
            put("ktlint_compose", "disabled")
            enabled.forEach { put("ktlint_compose_$it", "enabled") }
        }
}
