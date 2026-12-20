// The stand's root exists to hold two things: one command that runs everything, and the check that
// reads what the publish actually produced.

// ONE KOTLIN PLUGIN FOR THE WHOLE BUILD, applied nowhere and resolved once.
//
// Without this, each module that names Kotlin gets its own classloader scope, and the second one to
// declare a native target fails with "cannot set the value of property kotlinNativeBundleBuildService
// ... loaded with InstrumentingVisitableURLClassLoader" - two copies of one build service class,
// named by neither module. `apply false` at the root is the arrangement that gives them one.
plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    // The jvm half of the same jar, for the same scope: requested by a module with a version while
    // the root already carries one, Gradle refuses with "already on the classpath with an unknown
    // version" rather than picking either.
    alias(libs.plugins.kotlinJvm) apply false
    // The Compose compiler plugin, for `:compose-lib` alone and declared here for the reason above:
    // it loads through the Kotlin plugin.
    alias(libs.plugins.composeCompiler) apply false
    // KSP, for the same scope as the two above: it is a compiler plugin that loads through the
    // Kotlin plugin, so a version resolved separately in one module is the same classloader
    // question with a longer message.
    alias(libs.plugins.ksp) apply false
}

val publishTasks =
    listOf(
        ":jvm-lib:publishAllPublicationsToStandRepository",
        ":kmp-lib:publishAllPublicationsToStandRepository",
        ":platform:publishAllPublicationsToStandRepository",
        ":gradle-plugin:publishAllPublicationsToStandRepository",
    )

/**
 * READS THE REPOSITORY AFTER THE UPLOAD, rather than trusting that the upload happened.
 *
 * This is the whole reason the stand exists. A `kotlin("jvm")` module with no registered publication
 * builds fine, its publish task reports success, and it uploads nothing — Gradle's exit code cannot
 * tell that apart from a publish that worked. Neither can a human reading the log. Only looking at
 * what arrived can, and every gap the publish convention closes was found exactly this way, in a real
 * repository, long after a green build.
 */
// EMPTIED BEFORE EVERY RUN, or the evidence outlives the run that produced it.
//
// A directory repository accumulates. Yesterday's artefacts sitting beside today's would let this
// check pass on a run that published nothing at all — and the version-discovery above would see two
// versions and blame the convention. On CI the checkout is fresh and neither happens, which is
// exactly why it has to be arranged here: a check that only works on a machine that has never run it
// before is a check that stops working the moment anyone uses it.
val cleanStandRepo =
    tasks.register<Delete>("cleanStandRepo") {
        description = "Empties the stand repositories so a run cannot pass on last run's artefacts"
        delete(layout.buildDirectory.dir("repo"))
        // The `local` repository `sborka.publish` registers in every module. The convention does not
        // empty it — its readers walk `*/<version>/` — but the stand asserts the WHOLE list of what
        // landed, and a module left over from an earlier run would be counted.
        delete(layout.buildDirectory.dir("local-repo"))
    }

subprojects {
    // ON THE INDIVIDUAL PUBLISH TASKS, not on the `publishAllPublicationsTo…` aggregate. The
    // aggregate only DEPENDS ON the real publish tasks, so ordering the aggregate after the delete
    // leaves the delete free to run beside them — which it does under `org.gradle.parallel`, and
    // fails as "unable to delete directory" or, worse, as a publish whose output was removed after
    // it succeeded.
    tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>().configureEach {
        dependsOn(cleanStandRepo)
    }
}

val verifyPublications =
    tasks.register("verifyPublications") {
        group = "verification"
        description = "Checks what actually landed in the stand repository"
        dependsOn(publishTasks)

        val repoDir = layout.buildDirectory.dir("repo")
        val groupPath = "io/github/youndie/stand"

        // WHAT THE VERSION IS, ACCORDING TO THE PUBLISH RATHER THAN ACCORDING TO THIS TASK.
        //
        // The first version of this took the root project's version and built the expected paths from
        // it. That is the same number in two places, and CI found the second one: the publish workflow
        // passes `-PVERSION`, `sborka.base` puts it on every MODULE, and the stand's root — which
        // applies no convention — kept the head from `gradle.properties`. Every artefact then read as
        // missing, in a run that had published all of them correctly.
        //
        // So the version is DISCOVERED from what arrived, and the expectation is checked against it
        // separately below. That also catches something the arithmetic could not: two versions in the
        // directory at once.
        val expectedVersion = providers.gradleProperty("VERSION").orNull
        val central = providers.gradleProperty("sborka.central").orNull.toBoolean()
        outputs.upToDateWhen { false }

        doLast {
            val root = repoDir.get().asFile
            val moduleNames = listOf("jvm-lib", "platform", "kmp-lib", "kmp-lib-jvm", "kmp-lib-linuxx64")

            val versionsPerModule =
                moduleNames.associateWith { module ->
                    File(root, "$groupPath/$module")
                        .listFiles()
                        .orEmpty()
                        .filter { it.isDirectory }
                        .map { it.name }
                        .sorted()
                }

            val absent = versionsPerModule.filterValues { it.isEmpty() }.keys
            check(absent.isEmpty()) {
                "these modules published nothing at all, though every publish task reported success: " +
                    absent.sorted().joinToString()
            }

            val versions = versionsPerModule.values.flatten().distinct()
            check(versions.size == 1) {
                "the modules landed under more than one version — $versions. Two releases in one " +
                    "directory is what a version set on the publication but not on the project looks " +
                    "like from the outside."
            }
            val version = versions.single()

            if (expectedVersion != null) {
                check(version == expectedVersion) {
                    "-PVERSION was $expectedVersion and the artefacts arrived as $version. The archive " +
                        "tasks take their file names from the PROJECT version, so a version set on the " +
                        "publication alone ships files named after the fallback under the coordinate " +
                        "carrying the real one."
                }
            }

            fun artefact(
                module: String,
                suffix: String,
            ) = File(root, "$groupPath/$module/$version/$module-$version$suffix")

            val required =
                listOf(
                    // The plain Kotlin/JVM module: the shape that publishes nothing when the
                    // convention forgets it.
                    artefact("jvm-lib", ".jar"),
                    artefact("jvm-lib", ".pom"),
                    artefact("jvm-lib", "-sources.jar"),
                    // The platform: no sources to give away, only the component carrying constraints.
                    artefact("platform", ".pom"),
                    // The multiplatform module: a root publication plus one per target, and the file
                    // names carry the FULL version.
                    artefact("kmp-lib", ".module"),
                    artefact("kmp-lib-jvm", ".jar"),
                    artefact("kmp-lib-jvm", ".module"),
                    artefact("kmp-lib-linuxx64", ".module"),
                )

            // WHAT MAVEN CENTRAL ADDS TO THE LIST, and the only reason `sborka.central` exists.
            //
            // A Reposilite takes whatever it is given. Central refuses a release bundle that has no
            // javadoc jar beside the sources jar, and it refuses it at the portal — after the
            // version has been decided, tagged and published everywhere else, and with no way to
            // reuse the number. `withSourcesJar()` alone produced exactly four files (jar, sources,
            // module, pom); this is the difference, checked here rather than found there.
            //
            // Not the platform: a `java-platform` publishes constraints and no artefacts at all, and
            // Central asks for none.
            val forCentral =
                if (!central) {
                    emptyList()
                } else {
                    listOf(
                        artefact("jvm-lib", "-javadoc.jar"),
                        artefact("kmp-lib", "-javadoc.jar"),
                        artefact("kmp-lib-jvm", "-javadoc.jar"),
                    )
                }

            val missing = (required + forCentral).filterNot { it.isFile }
            check(missing.isEmpty()) {
                "these were not published, though every publish task reported success:\n  " +
                    missing.joinToString("\n  ") { it.relativeTo(root).path } +
                    if (missing.any { it.name.endsWith("-javadoc.jar") }) {
                        "\n(sborka.central is on, so a javadoc jar is part of the shape: Central " +
                            "refuses a bundle without one, and refuses it after the version is spent)"
                    } else {
                        ""
                    }
            }

            // THE POM SAYS WHO OWNS IT. Derived from one property in `gradle.properties` rather than
            // pasted into every repository, and the three scm strings are the part that got pasted
            // wrong.
            val pom = artefact("jvm-lib", ".pom").readText()
            listOf(
                "<url>https://github.com/youndie/sborka</url>",
                "scm:git:git://github.com/youndie/sborka.git",
                "scm:git:ssh://git@github.com/youndie/sborka.git",
                // The developer's own url, which is built from a DIFFERENT value than the three above
                // and was the one that was wrong.
                "<url>https://github.com/youndie</url>",
            ).forEach { fragment ->
                check(pom.contains(fragment)) { "the published pom does not carry $fragment" }
            }

            // AND NOTHING IN IT MAY LOOK LIKE A PROVIDER THAT WAS PRINTED INSTEAD OF READ.
            //
            // `"https://github.com/$developerId"` compiles, publishes, and puts
            // `or(provider(?), fixed(youndie))` in the pom: `Provider.toString()` is a description of
            // how the value would be computed. The fragments above only cover the strings somebody
            // thought to list, so this covers the shape instead — every pom, every field.
            listOf("provider(", "fixed(", "property(", "Provider<").forEach { leak ->
                check(!pom.contains(leak)) {
                    "the published pom contains '$leak' — a Provider was interpolated into a string " +
                        "somewhere instead of being read, and what shipped is its description rather " +
                        "than its value:\n" + pom.lines().filter { it.contains(leak) }.joinToString("\n")
                }
            }

            // THE JVM FLOOR IS IN THE METADATA, on the variant a consumer actually takes.
            //
            // A multiplatform module publishes its jvm variants with no `org.gradle.jvm.version` at
            // all unless something puts it there, and without it Gradle has nothing to refuse a
            // too-old consumer with: resolution succeeds, compilation succeeds, and the failure
            // arrives at class loading as UnsupportedClassVersionError.
            val jvmModule = artefact("kmp-lib-jvm", ".module").readText()
            check(jvmModule.contains("\"org.gradle.jvm.version\": 17")) {
                "the kmp-lib jvm variant carries no org.gradle.jvm.version = 17. Published metadata " +
                    "without it lets a consumer below the floor resolve this library and fail at class " +
                    "loading, with a message naming a bytecode version rather than the library."
            }

            // AND THE BYTECODE ITSELF, not only what the metadata claims about it.
            //
            // The attribute and the class files are set by different things and can disagree: a
            // module on a toolchain of 21 with a floor of 17 advertised 17 and shipped class file 65,
            // which needs Java 21. Gradle lets the consumer through — the attribute says they are
            // welcome — and the failure arrives at class loading as UnsupportedClassVersionError,
            // naming a class file version and nothing about the library. Every machine that builds it
            // is too new to see it.
            //
            // Java 17 is class file 61, and every release since is one more.
            val expectedClassFile = 17 + 44
            val jars =
                listOf(artefact("jvm-lib", ".jar"), artefact("kmp-lib-jvm", ".jar"))
            var classesRead = 0
            val tooNew = mutableListOf<String>()
            jars.forEach { jar ->
                java.util.zip.ZipFile(jar).use { archive ->
                    val classes = archive.entries().toList().filter { it.name.endsWith(".class") }
                    classes.forEach { entry ->
                        classesRead++
                        val header = archive.getInputStream(entry).use { it.readNBytes(8) }
                        val major = ((header[6].toInt() and 0xFF) shl 8) or (header[7].toInt() and 0xFF)
                        if (major != expectedClassFile) {
                            tooNew += "${jar.name}!${entry.name}: class file $major, expected $expectedClassFile"
                        }
                    }
                }
            }
            // A run that read no class files would pass every comparison below by finding nothing.
            check(classesRead > 0) { "no class files were read out of $jars — the check proved nothing" }
            check(tooNew.isEmpty()) {
                "the bytecode does not match the floor the metadata advertises:\n  " +
                    tooNew.joinToString("\n  ")
            }

            logger.lifecycle(
                "verifyPublications: ${required.size} artefacts at $version, the pom, the jvm floor " +
                    "and $classesRead class files at Java 17",
            )
        }
    }

// THE `local` REPOSITORY, READ BACK AS ONE TREE (#120).
//
// `sborka.publish` registers `local` at the ROOT build's `build/local-repo` in every module, so that a
// pre-flight before a publish and a read-back after it have the whole list of coordinates in one
// place, rather than `~/.m2` (never empty) or a list somebody typed (kore 0.1.0 shipped without a
// module that way). This publishes every module of the stand into it and demands the EXACT list: the
// multiplatform root and each of its targets, the plain JVM module, the platform, the Gradle plugin
// and its marker. A module missing is the defect the repository exists for; a module too many is a
// second writer.
//
// `:platform` declares `local` itself, at the same directory, the way kafkakn does — so the list below
// also says that a module's own declaration is adopted rather than doubled.
val localPublishTasks =
    listOf(":jvm-lib", ":kmp-lib", ":platform", ":gradle-plugin")
        .map { "$it:publishAllPublicationsToLocalRepository" }

val verifyLocalRepository =
    tasks.register("verifyLocalRepository") {
        group = "verification"
        description = "Checks that every module published into the one local repository"
        dependsOn(localPublishTasks)
        val repoDir = layout.buildDirectory.dir("local-repo")
        val expectedVersion = providers.gradleProperty("VERSION").orNull
        outputs.upToDateWhen { false }
        doLast {
            val root = repoDir.get().asFile
            // A Maven directory repository keeps `maven-metadata.xml` beside the version directories of
            // each artefact, so that file is what names a coordinate — not a list kept here by hand.
            val coordinates =
                root
                    .walkTopDown()
                    .filter { it.name == "maven-metadata.xml" }
                    .map { it.parentFile }
                    .associate { artefact ->
                        val group = artefact.parentFile.relativeTo(root).invariantSeparatorsPath.replace('/', '.')
                        "$group:${artefact.name}" to
                            artefact.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.sorted()
                    }.toSortedMap()

            val expected =
                sortedSetOf(
                    "io.github.youndie.stand:gradle-plugin",
                    "io.github.youndie.stand:jvm-lib",
                    "io.github.youndie.stand:kmp-lib",
                    "io.github.youndie.stand:kmp-lib-jvm",
                    "io.github.youndie.stand:kmp-lib-linuxx64",
                    "io.github.youndie.stand:platform",
                    "stand.noop:stand.noop.gradle.plugin",
                )
            check(coordinates.keys == expected) {
                "the local repository at $root holds a different set of coordinates than the stand publishes." +
                    "\n  missing: ${expected - coordinates.keys}\n  unexpected: ${coordinates.keys - expected}"
            }
            val versions = coordinates.values.flatten().toSortedSet()
            check(versions.size == 1) { "the local repository holds more than one version: $coordinates" }
            if (expectedVersion != null) {
                check(versions.single() == expectedVersion) {
                    "-PVERSION was $expectedVersion and the local repository holds ${versions.single()}"
                }
            }
            logger.lifecycle(
                "verifyLocalRepository: ${coordinates.size} coordinates at ${versions.single()} in ${root.name}",
            )
        }
    }

/**
 * WHEN EACH WASM LINK RAN, written down by the links themselves (sborka#132).
 *
 * A link also MEETS the other one before it starts: it waits until both have arrived, or until
 * [MEETING_MILLIS] has passed. Without the meeting, two small links on a fast machine could finish
 * one before the other started even with nothing queuing them, and the check below would pass for
 * the wrong reason. With it, two links that MAY run together DO: the queue in `sborka.base` is then
 * the only thing that can keep them apart, and the run with the switch off proves the observer sees
 * an overlap when there is one.
 *
 * The price is one wait per queued run: the first link holds the slot while it waits for a second
 * that cannot arrive. 20 s rather than less because the control has to hold on a loaded runner — the
 * two links start within milliseconds of each other on a quiet machine, and a meeting missed by a
 * slow compile would be a red control on a correct queue.
 */
abstract class WebLinkTimeline : BuildService<BuildServiceParameters.None> {
    private val starts = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val ends = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val arrivals = java.util.concurrent.CountDownLatch(LINKS)

    fun started(path: String) {
        starts[path] = System.nanoTime()
        arrivals.countDown()
        arrivals.await(MEETING_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    fun finished(path: String) {
        ends[path] = System.nanoTime()
    }

    fun intervals(): Map<String, LongRange> = starts.mapValues { (path, start) -> start..(ends[path] ?: start) }

    companion object {
        const val LINKS = 2
        const val MEETING_MILLIS = 20_000L
    }
}

val webLinkTimeline = gradle.sharedServices.registerIfAbsent("standWebLinkTimeline", WebLinkTimeline::class) {}
val webLinks = listOf(":wasm-one", ":wasm-two").map { "$it:compileDevelopmentExecutableKotlinWasmJs" }

subprojects {
    tasks.matching { it.path in webLinks }.configureEach {
        usesService(webLinkTimeline)
        // Always run, never from the cache: a link that did not run leaves nothing on the timeline.
        outputs.cacheIf { false }
        outputs.upToDateWhen { false }
        val timeline = webLinkTimeline
        doFirst { timeline.get().started(path) }
        doLast { timeline.get().finished(path) }
    }
}

// THE QUEUE, CHECKED BY WHAT HAPPENED RATHER THAN BY HOW IT IS WIRED. With the switch on (the
// default) the two links must not overlap; with `-Psborka.serializeWebLinks=false` they must — CI
// runs both, and the second is what says this check can see an overlap at all.
val verifyWebLinks =
    tasks.register("verifyWebLinks") {
        group = "verification"
        description = "Checks that sborka.base ran the two wasm links one at a time"
        dependsOn(webLinks)
        usesService(webLinkTimeline)
        outputs.upToDateWhen { false }
        val timeline = webLinkTimeline
        val serialized = providers.gradleProperty("sborka.serializeWebLinks").orNull?.toBooleanStrictOrNull() ?: true
        doLast {
            val intervals = timeline.get().intervals()
            check(intervals.size == WebLinkTimeline.LINKS) {
                "expected ${WebLinkTimeline.LINKS} wasm links to have run, the timeline has ${intervals.keys} — " +
                    "a link that did not run proves nothing about the queue"
            }
            val (a, b) = intervals.values.toList()
            // In nanoseconds for the verdict, so that an overlap under a millisecond is still one.
            val overlapNanos = minOf(a.last, b.last) - maxOf(a.first, b.first)
            val overlapMillis = overlapNanos / 1_000_000
            if (serialized) {
                check(overlapNanos <= 0) {
                    "the two wasm links ran at the same time for $overlapMillis ms although " +
                        "sborka.serializeWebLinks is on: $intervals"
                }
            } else {
                check(overlapNanos > 0) {
                    "the two wasm links did not overlap with sborka.serializeWebLinks=false, so this check " +
                        "cannot tell a queue from luck: $intervals"
                }
            }
            logger.lifecycle(
                "verifyWebLinks: serializeWebLinks=$serialized, overlap ${maxOf(overlapMillis, 0)} ms " +
                    "(gap ${maxOf(-overlapMillis, 0)} ms)",
            )
        }
    }

tasks.register("check") {
    group = "verification"
    description = "Runs every module's checks and reads what the publish produced"
    dependsOn(subprojects.map { "${it.path}:check" })

    // AND the tasks the conventions REGISTER, which `check` does not reach on its own. A task that is
    // registered and never executed is the shape of defect these conventions exist to catch: it
    // compiles, it appears in `tasks`, and it fails the first time somebody runs it.
    //
    // Except `:jvm-lib:mutationTest`, which CI runs as a step of its own: kaputt instruments the
    // compilations only when the task is NAMED on the command line, and reached from here it refuses
    // to run (`ran as a dependency of another task`), which is the right refusal.
    dependsOn(":gradle-plugin:verifyPublicationShape")
    dependsOn(verifyPublications)
    dependsOn(verifyLocalRepository)
    dependsOn(verifyWebLinks)
}
