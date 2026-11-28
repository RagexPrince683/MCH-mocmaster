import java.io.StringReader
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

tasks.register("printVersion") {
    group = "Versioning"
    description = "Prints the mod version from version.properties."
    val versionToPrint = releaseVersion
    doLast { println(versionToPrint) }
}
