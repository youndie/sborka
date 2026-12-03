plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeCompiler)
    id("io.github.youndie.sborka.jvm")
    id("io.github.youndie.sborka.lint")
}

// THE ONE MODULE HERE WITH THE COMPOSE COMPILER PLUGIN, and it has it for `sborka.lint` to notice.
//
// The convention adds a second rule set to `ktlintRuleset` where this plugin is applied, and hands
// ktlint the list of its rules that run. Both halves are silent when they fail — a rule set that did
// not load finds nothing, and neither does a selection ktlint did not receive — so `ComposeRules.kt`
// holds one function for each, and the module is green only while both arrived.
//
// The runtime and nothing else of Compose: enough for `@Composable` and an effect to compile, on the
// JVM, with no UI artefact and no Compose Gradle plugin. sborka configures no Compose; this is a
// fixture for the linter, not a shape of module the conventions support.

dependencies {
    implementation(libs.compose.runtime)
}
