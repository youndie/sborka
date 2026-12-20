package io.github.youndie.sborka

import dev.pott.kaputt.gradle.MutationExtension

// Mutation testing as a run rather than an exercise.
//
// Seven mutations made by hand in one repository found two guards NOTHING caught, and two tests that
// passed for a different reason than the one written in their names. Such a test is green, looks like
// coverage, and stays green if the check it was written for is removed. Hence a task: the same
// question asked in order, rather than wherever attention happened to reach.
//
// THE TASK IS NOT PART OF `check` AND MUST NOT BE. Its result is not a threshold but a list of
// survivors, each of which is read on its own, and a survivor is a hypothesis, not a verdict: it says
// a mutation went unnoticed, not which lever is the right one to add.
//
// THE ENGINE IS KAPUTT, a Kotlin compiler plugin, not pitest. pitest mutates JVM bytecode, so it saw
// neither a Kotlin/Native target nor the source a mutant came from, it needed a package to be told,
// and its forked minions got none of the `Test` task's arguments. kaputt mutates IR, runs every
// Kotlin target's own tests, and forks with the `Test` task's JVM arguments.
//
// THE DEFAULT IS THE CHANGE, not the module: only the lines changed since `origin/main`, plus what is
// uncommitted. That is the run somebody makes after writing a test and the code it tests - seconds,
// not the tens of minutes a whole module takes - and a module-wide run is one property away:
// `-Pmutation.changedLines=false`, or `-Pmutation.since=<ref>` for another base.
//
// Applied per module, on purpose: the modules worth mutating are the ones holding code that runs in
// production, and a benchmark or a fuzz target is neither.

plugins {
    id("io.github.youndie.sborka.base")
    id("dev.pott.kaputt")
}

extensions.configure<MutationExtension>("mutation") {
    since.convention("origin/main")
    changedLinesOnly.convention(true)
}
