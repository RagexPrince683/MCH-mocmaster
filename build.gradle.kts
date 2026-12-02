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
