// How often does each rule of io.nlopez.compose.rules fire on this portfolio?
//
// The question `sborka.lint` has to answer before it puts a rule set on `ktlintRuleset` for every
// module that applies the Compose compiler plugin: a rule nobody counted is a red build in fifteen
// repositories on the day they take the next sborka.
//
//   gradle -p docs/research/compose-rules-probe probe -Prepos=<directory of checkouts> -Pout=<directory>
//
// writes one ktlint JSON report per checkout into `out`; `summary.py` reads them. The versions are
// the two `sborka.lint` pins, typed here because this build has no access to the generated constants.

// The `java` plugin for its `runtimeClasspath` and nothing else: ktlint-cli publishes its runtime
// twice, plain and shadowed, and kotlin-stdlib publishes one variant per platform — a bare
// configuration can choose between neither, and the one that names only the first comes back
// without a stdlib jar.
plugins {
    java
}

repositories {
    mavenCentral()
}

dependencies {
    runtimeOnly("com.pinterest.ktlint:ktlint-cli:1.8.0")
    runtimeOnly("io.nlopez.compose.rules:ktlint:0.6.10")
}

val ktlint = configurations.runtimeClasspath

val repos = providers.gradleProperty("repos").map { file(it) }
val out = providers.gradleProperty("out").map { file(it) }

val checkouts =
    repos
        .map { root -> root.listFiles { f -> f.isDirectory && f.resolve(".git").exists() }.orEmpty().sortedBy { it.name } }
        .getOrElse(emptyList())

val perCheckout =
    checkouts.map { checkout ->
        tasks.register<JavaExec>("probe-${checkout.name}") {
            classpath = files(ktlint)
            mainClass.set("com.pinterest.ktlint.Main")
            workingDir = checkout
            // The rule set is on the classpath beside the CLI, which is how ktlint-gradle's worker
            // loads it too: through `META-INF/services`, not through `-R`.
            args(
                "--reporter=json,output=${out.get().resolve(checkout.name + ".json").invariantSeparatorsPath}",
                "**/src/**/*.kt",
                "!**/build/**",
            )
            // Findings are the product; ktlint exits 1 when it has any.
            isIgnoreExitValue = true
        }
    }

tasks.register("probe") {
    dependsOn(perCheckout)
}
