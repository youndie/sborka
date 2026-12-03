// A FILE-LEVEL SUPPRESSION, AND NOT BY CHOICE. On ktlint 1.8.0 a `@Suppress` on the function, on its
// parameter or on the effect does not silence this rule set's findings; `@file:Suppress` does. Tried
// here in all four places before this one was kept — `docs/conventions.md` has the table.
@file:Suppress(
    "ktlint:compose:lambda-param-in-effect",
    "the stand has no screen; this effect exists to name a rule that must be loaded and switched on",
)

package stand.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * WHAT PROVES THE COMPOSE RULE SET REACHED KTLINT, by staying green — `Kapkan.kt`'s trick, on the
 * second rule set.
 *
 * `sborka.lint` puts `io.nlopez.compose.rules:ktlint` on `ktlintRuleset` in a module that applies the
 * Compose compiler plugin. ktlint's own `ktlint-suppression` rule refuses an id naming a rule nobody
 * loaded, so this file lints only while `compose:lambda-param-in-effect` is really there. Delete the
 * `plugins.withId` block in `lint.gradle.kts` and the stand goes red here, naming the rule.
 *
 * AND IT IS A REAL FINDING UNDER THE SUPPRESSION, not a decoration: the effect is keyed on `Unit`, so
 * it goes on calling the `onTick` of the first composition after the caller has passed another.
 * Remove the annotation above and the module goes red with the rule's own message — which is the
 * proof that the rule is switched ON, the half a suppression cannot give.
 */
@Composable
public fun Ticker(onTick: () -> Unit) {
    LaunchedEffect(Unit) { onTick() }
}
