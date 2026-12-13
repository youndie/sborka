// A consumer of sborka, standing in for the nineteen real ones.
//
// It asks for the plugins BY ID through `includeBuild`, which is how a repository will ask for them
// by id through a published marker: the same resolution path, without a publish in the middle.

pluginManagement {
    includeBuild("../build-logic")
    repositories {
        // razves, applied by `:native-service` the way a repository applies it. Written out by hand
        // here for the same reason every repository writes it out: `pluginManagement` is evaluated
        // before any settings plugin is applied, so the one sborka brings arrives too late to resolve
        // a plugin. First, for the reason the settings plugin gives where it warns about the order.
        maven("https://reposilite.kotlin.website/snapshots") {
            content { includeGroupByRegex("io\\.github\\.youndie.*") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

// AND AGAIN, OUTSIDE `pluginManagement`, WHICH IS NOT A DUPLICATE.
//
// The one above makes the conventions resolvable AS PLUGINS, by id through their markers. It does not
// substitute ordinary dependencies — and `sborka.lint` asks for one: `io.github.youndie.sborka:kapkan`
// on ktlint's `ktlintRuleset` configuration, because that is how a rule set jar is handed to ktlint.
//
// Without this line the stand went looking for the rule set on Maven Central and on the snapshot
// server, at the version this build has not published yet, and failed with "Could not find
// io.github.youndie.sborka:kapkan:0.1.0". Which is the stand doing its job: the composite the root
// build makes hid it, because there both halves are included at the top level, and CI runs the stand
// on its own — the way a repository does.
includeBuild("../build-logic")

// The settings plugin, applied the way a repository applies it. It brings the repositories, the
// `wip` catalog and the `.editorconfig` check with it — so a rename of any of those fails here.
plugins {
    id("io.github.youndie.sborka.settings")
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "stand"

include(":jvm-lib")
include(":kmp-lib")
include(":platform")
include(":gradle-plugin")

// The KSP pair: a fixture processor, and the multiplatform module `sborka.kmp` wires it into.
// Split in two because that is the shape a repository has — the processor is a module of its own,
// and what the convention configures is the consumer.
include(":ksp-processor")
include(":kmp-ksp")

// And the negative control: the same KSP plugin with a processor on a platform source set, which
// the convention has to leave alone. A gate that fires here switches off the task that module
// depends on and leaves a green build with nothing generated.
include(":kmp-ksp-platform")
include(":native-service")

// The same convention with two native targets: the layout it produces differs, and both halves
// have to be exercised (#80).
include(":native-service-multi")

// The JVM half of a service, the module `application` and zavarnik need because neither applies to
// a multiplatform one.
include(":distribution")

// Two wasm executables, for the one-link-at-a-time queue in `sborka.base` (#132): the root's
// `verifyWebLinks` reads whether their links ran one after the other.
include(":wasm-one")
include(":wasm-two")

// A library with a C binding, for the refusal of a cinterop klib that a consumer cannot link
// (sborka#116). Its default shape is the stand's `check`; CI runs the shapes that must be refused.
include(":cinterop-lib")

// The one module with the Compose compiler plugin: `sborka.lint` adds a second rule set where that
// plugin is applied, and this is where the stand sees it arrive.
include(":compose-lib")
