import java.io.StringReader
import java.util.Locale
import java.util.Properties

plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

val versionFile = layout.projectDirectory.file("version.properties")
val versionProperties = Properties().apply {
    load(StringReader(providers.fileContents(versionFile).asText.get()))
}
val releaseVersion = versionProperties.getProperty("mod_version")?.trim()
    ?.takeIf { it.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) }
    ?: throw GradleException("Set mod_version=x.y.z in version.properties.")

version = releaseVersion
extra["modVersion"] = releaseVersion
base.archivesName.set("MCHeliOverdrive")

// Keep the offline entry point out of the distributed mod. Use the same mapped
// classes and dependencies as compileJava, without launching Forge or devmods.
val mainSource = sourceSets.main.get()
val validation = sourceSets.create("validation") {
    compileClasspath += mainSource.output + mainSource.compileClasspath.filter { !it.name.contains("jabel", true) }
    runtimeClasspath += compileClasspath
}
tasks.named<JavaCompile>(validation.compileJavaTaskName) {
    options.annotationProcessorPath = files()
}
val builtInAssets = layout.projectDirectory.dir("src/main/resources/assets/mcheli")
val candidate = providers.gradleProperty("definitionPath")
fun JavaExec.useDefinitionValidator() {
    classpath = validation.runtimeClasspath
    mainClass.set("mcheli.MCH_DefinitionValidator")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(8)) })
}
val validateBuiltIns = tasks.register<JavaExec>("validateBuiltInDefinitions") {
    group = "verification"
    description = "Validate built-in vehicle and weapon definitions using the game parsers."
    useDefinitionValidator()
    args(builtInAssets.asFile.absolutePath)
}
val definitionCheck = if (candidate.isPresent) {
    tasks.register<JavaExec>("validateCandidateDefinition") {
        useDefinitionValidator()
        standardInput = System.`in`
        args(providers.gradleProperty("definitionAssets").getOrElse(builtInAssets.asFile.absolutePath),
            candidate.get(), providers.gradleProperty("definitionIdentity").getOrElse(candidate.get()),
            providers.gradleProperty("definitionModel").getOrElse(""))
    }
} else {
    validateBuiltIns
}
tasks.register("validateDefinitions") {
    group = "verification"
    description = "Validate built-in definitions or a single toolkit candidate from standard input."
    dependsOn(definitionCheck)
}

tasks.named("check") { dependsOn(validateBuiltIns) }
tasks.matching { it.name == "publish" || it.name == "publishToMavenLocal" }.configureEach {
    dependsOn(validateBuiltIns)
}
tasks.withType<Jar>().configureEach { dependsOn(validateBuiltIns) }
tasks.withType<org.gradle.api.publish.maven.tasks.AbstractPublishToMaven>().configureEach {
    dependsOn(validateBuiltIns)
}

tasks.processResources {
    filesMatching("assets/mcheli/lang/*.lang") {
        // Minecraft 1.7.10 requests region codes such as en_US with case-sensitive JAR paths.
        val locale = Regex("^([a-z]{2})_([a-z]{2})\\.lang$").matchEntire(name)
        if (locale != null) {
            name = "${locale.groupValues[1]}_${locale.groupValues[2].uppercase(Locale.ROOT)}.lang"
        }
    }
}

tasks.register("printVersion") {
    group = "Versioning"
    description = "Prints the mod version from version.properties."
    val versionToPrint = releaseVersion
    doLast { println(versionToPrint) }
}
