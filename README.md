# sborka

**My Gradle conventions, as a plugin.**

The coordinate and the version, the toolchain and the JVM floor, publishing, the formatter, the test
gate, the multiplatform mechanics, the native service, resolution settings and a shared version
catalog — one line each in `gradle.properties` instead of dozens of lines of Kotlin per repository.

```kotlin
// settings.gradle.kts
plugins { id("io.github.youndie.sborka.settings") version "<version>" }

// a module
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    id("io.github.youndie.sborka.kmp")
    id("io.github.youndie.sborka.lint")
    id("io.github.youndie.sborka.publish")
}
```

---

## The plugins

| id | what it does |
|---|---|
| `io.github.youndie.sborka.settings` | repositories with content filters, the `wip` catalog, the `.editorconfig` check, and two reports read by a person rather than a build — `kapkanJoins`, what this repository built and never called, and `kapkanMethodSizes`, the bodies C2 is being asked to inline — applied in `settings.gradle.kts` |
| `…sborka.base` | group, version, toolchain |
| `…sborka.lint` | ktlint at a pinned version, generated sources excluded, and **kapkan** — seven rules that each encode one defect this stack paid a stand run to find. In a module that applies the Compose compiler plugin, eight rules of [compose-rules](https://github.com/mrmans0n/compose-rules) beside them — the eight that find behaviour rather than shape, chosen from 36 by [counting all of them over the portfolio](docs/research/compose-rules-probe/results-2026-12-03.txt) |
| `…sborka.test` | JUnit Platform, a failure readable in the run log, an enforced BOM — the check that **every declared `@Test` was executed**, and, for the native and browser suites the comparison cannot reach, the one that **a suite which ran nothing does not pass** |
| `…sborka.jvm` | `base` + `test` + `explicitApi`, `-Werror`, `jvmTarget` taken from the floor |
| `…sborka.kmp` | the same for multiplatform — **except the target list**, which is a repository's argument rather than a convention |
| `…sborka.publish` | the publication, a pom derived from one property, a sources jar, the floor attribute, an `.aar` named with its version |
| `…sborka.mutation` | `mutationTest` on [kaputt](https://github.com/youndie/kaputt), a Kotlin compiler plugin: every target's own tests, the lines changed since `origin/main` by default; deliberately not wired into `check` |
| `…sborka.native-service` | the binary's name, the allocator page size (16 KiB for many threads and a small heap; set 256 for a heap of gigabytes and few threads), staging under `build/native`, `writeNativeDockerfile`, `nativeImageTar` (an OCI image with no Docker daemon, refused when the base cannot load the binary) |
| `…sborka.jvm-distribution` | the module a KMP service needs for `installDist` and an AOT cache, because `application` and zavarnik are `kotlinJvm`-only: the main class, zavarnik's readiness URL, and a refusal of the module name that puts two jars of one name in `lib/` |

Plus what a repository's CI asks for by name rather than by copy:

| what | where |
|---|---|
| `.github/actions/setup-kotlin` | Java, Gradle and the Kotlin/Native cache in one step and at one version |
| `.github/actions/determine-version` | the head of the version from `gradle.properties`, run number on the tail; refuses a `-SNAPSHOT` head and a head that is already tagged `v<head>` |
| `.github/actions/prepare-tree` | what a build needs before Gradle — Debian packages and a script from the repository's own tree — both checked before either is acted on; used by `central.yaml`, `portal.yaml` and `publish-wip.yaml` through their `apt-packages` and `prepare` inputs |
| `.github/workflows/publish-wip.yaml` | the whole snapshot publish, called with `uses:` — checkout, setup, version, the publish, and the proba job that asks the server what a consumer would resolve |

The first three are steps, which is all a composite action can be. The fourth is a workflow because the
thing being shared is a job and a second job waiting on it, and neither fits in a step.

And one more thing a repository extends by name rather than copies — its Renovate configuration:

```json
{ "extends": ["github>youndie/sborka", "github>youndie/sborka:automerge-harness"] }
```

`default.json` holds what nineteen repositories had already agreed on by writing it separately: one
Monday batch, the kotlin / kotlinx / sborka / ci-actions groups, the guard against
`kotlinx-datetime`'s `-compat` builds (which are the new version compiled against an OLD API, and
Renovate reads them as upgrades), and majors going to a human. `automerge-harness.json` is separate because
it has a precondition — it is only safe where a pull request actually runs the build. `automerge-own.json`
is a third, for the portfolio's own artefacts (`io.github.youndie.*`, short of a major), with that
precondition and one more: a merge to `main` must not deploy anything by itself
([migration.md](docs/migration.md) §8).

## Quick start

**`settings.gradle.kts`** — the snapshot repository is written out by hand, and it has to be:
`pluginManagement` is evaluated before any settings plugin is applied, including this one. It goes
**first**: Gradle asks plugin repositories in order, and a `429 Too Many Requests` from Central in front
of it fails the build as "plugin was not found", with no status code, though the plugin is right there.
Filtered to the portfolio's groups, it is never asked for anything else.

```kotlin
pluginManagement {
    repositories {
        // First, and filtered: an error from any repository in front of it fails the plugin lookup
        // as "not found" (see sborka's settings plugin, which warns when it is not first).
        maven("https://reposilite.kotlin.website/snapshots") {
            content {
                // Обе группы. Портфель переезжает на `io.github.youndie`, и sborka уже там —
                // маркер плагина и jar за ним лежат под новой. Старую держат версии библиотек,
                // выложенные до переезда: они с сервера никуда не делись и резолвятся как прежде.
                includeGroupByRegex("io\\.github\\.youndie.*")
                includeGroupByRegex("ru\\.workinprogress.*")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("io.github.youndie.sborka.settings") version "<version>"
}
```

**`gradle.properties`** — what used to be code:

```properties
version=0.4.0
sborka.group=io.github.youndie.mylib
sborka.repository=youndie/mylib
sborka.description=One line about what this library is
sborka.jvmToolchain=25
sborka.jvmFloor=21
```

`sborka.jvmFloor` is chosen **deliberately**: it is the oldest Java a consumer may be on, not the one
the library happened to be built with.

Step by step — [docs/migration.md](docs/migration.md). What each plugin reads and which properties
exist — [docs/conventions.md](docs/conventions.md). Why it is built this way —
[docs/decisions.md](docs/decisions.md). (Those three are in Russian.)

The layered half of the documentation — the research behind the perf-lint with the profile
shares it rests on, the rules as behaviour, and one document per module — starts at
[docs/README.md](docs/README.md), in English.

## What is published

| artefact | what it is |
|---|---|
| `io.github.youndie.sborka:conventions` | the project plugins |
| `io.github.youndie.sborka:settings` | the settings plugin |
| `io.github.youndie.sborka:core` | what both halves share: the reference `.editorconfig` and the release version |
| `io.github.youndie.sborka:catalog` | the versions several repositories have to keep identical |
| `io.github.youndie.sborka:kapkan` | the ktlint rule set `sborka.lint` puts on `ktlintRuleset` — not a plugin: ktlint loads it through `META-INF/services` |

The plugins are three jars rather than one, and that is not cosmetic. Gradle picks a classloader by classpath: a
settings plugin and a project plugin shipped in one jar share a loader — the one that has no Kotlin
plugin beneath it — and the project plugin then fails with `NoClassDefFoundError` on a class that is
demonstrably among its own dependencies. The details are in
[docs/decisions.md](docs/decisions.md).

## Checking it

```bash
./gradlew check
```

This builds the plugins, runs their tests, and **applies them in a separate build**: `stand/`, which
asks for the plugins by id through `includeBuild`, the way a repository will ask through a published
marker. The stand publishes into a directory and then reads what landed there — artefact names, class
file versions inside the jars, the floor attribute in the metadata, the contents of the pom. Without
that, "the plugin applied" and "the plugin did the thing it exists for" are two different claims and
nobody is making the second one.

There are things the stand cannot ask, and that is written down rather than left implicit: what it
cannot see, the first build that takes the plugins finds — [the list of what they
found](docs/decisions.md#что-нашли-миграции).

## Licence

MIT.
