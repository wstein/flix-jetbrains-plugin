plugins { id("io.github.wstein.flix-spec") version "0.81.0-20261129.204855-1" }

repositories {
    ivy {
        name = "qualifiedFlixSpec081"
        url = uri("https://wstein.github.io/flix-spec/maven/io/github/wstein/")
        patternLayout { artifact("[artifact]/0.81.0-SNAPSHOT/[artifact]-[revision].[ext]") }
        metadataSources { artifact() }
        content { includeGroup("io.github.wstein") }
    }
}

flixSpec {
    runnerVersion.set("0.81.0-20261129.204855-1")
    specVersion.set("0.81.0-20261129.204855-1")
    actualDirectory.set(layout.projectDirectory.dir("../language/build/flix-spec-projection-081"))
    projectionMap.set(layout.projectDirectory.file("../language/src/test/resources/conformance/projection-map.json"))
    baseline.set(4)
    recoveryBaseline.set(4)
    depthFloor.set(63)
    recoveryDepthFloor.set(65)
    accepted.set(layout.projectDirectory.file("../language/src/test/resources/conformance/accepted-081.json"))
}

val pilotBundle = tasks.register<Copy>("pilotBundle") {
    from(configurations.named("flixSpecBundle"))
    into(layout.buildDirectory.dir("pilot-input"))
    rename { "spec.jar" }
}
val emitAdapterProjections = tasks.register<Exec>("emitAdapterProjections") {
    dependsOn("prepareFlixSpec", pilotBundle)
    workingDir(layout.projectDirectory.dir(".."))
    val bundle = layout.buildDirectory.file("pilot-input/spec.jar").get().asFile
    val output = layout.projectDirectory.dir("../language/build/flix-spec-projection-081").asFile
    commandLine("./gradlew", ":language:test", "--tests",
        "org.flixlang.intellij.lang.FlixSpecConformanceTest.testFixturesParseAndProject",
        "--tests", "org.flixlang.intellij.lang.FlixSpecConformanceTest.testProjection*", "--rerun",
        "-PflixSpec.candidateData=$bundle",
        "-PflixSpec.candidateSha256=5e95e6400e9c87193b46f32f9a45e468101390874d29f16f2b92e16a5051d098",
        "-PflixSpec.pilotBundle=$bundle", "-PflixSpec.projectionDir=$output")
}
tasks.named("flixSpecCheck") {
    dependsOn(emitAdapterProjections)
    outputs.upToDateWhen { false }
}
