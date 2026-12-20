plugins {
    alias(libs.plugins.kotlinJvm)
    id("io.github.youndie.sborka.jvm")
    id("io.github.youndie.sborka.lint")
    id("io.github.youndie.sborka.publish")
    id("io.github.youndie.sborka.mutation")
}

// A `kotlin("jvm")` module is the case that publishes NOTHING with a green exit code when the
// convention forgets to register a publication for it. It is first in the stand for that reason.

publishing {
    repositories {
        maven {
            name = "stand"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}

// THE CONTROL FOR THE FORKS' ARGUMENTS, said once, on the `Test` task.
//
// `ForkedArgumentTest` fails without this property. kaputt forks every mutant run with the `Test`
// task's own JVM arguments, so this one line has to reach `test` and `mutationTest` both: an engine
// that forked without it would fail its baseline here, in a run nobody had to remember to make.
tasks.withType<Test>().configureEach {
    systemProperty("stand.forkArgument", "delivered")
}

// THE WHOLE MODULE, not the change. The convention mutates the lines changed since `origin/main`,
// and on a pull request that does not touch this module that is nothing: a run of zero mutants
// passes and proves no more than a task that never ran.
mutation {
    since.unsetConvention()
}
