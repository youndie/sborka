package stand.compose

import androidx.compose.runtime.Composable

/**
 * WHAT PROVES THE SELECTION REACHED KTLINT TOO, by the same staying green.
 *
 * A composable that returns nothing and is named in lower case is a finding of `compose:naming-check`,
 * one of the 28 rules of the set that `ComposeRules` leaves off. Nothing suppresses it here. So this
 * file lints only while ktlint has been told that the set is off and eight rules are on: lose
 * `additionalEditorconfig` in `lint.gradle.kts` and every rule of the set is on by default, this one
 * included, and the stand goes red on a function that does nothing.
 *
 * A file of its own because the suppression next door is file-wide.
 */
@Composable
public fun unselected() {
    Ticker(onTick = {})
}
