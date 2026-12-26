import dev.architectury.pack200.java.Pack200Adapter
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    kotlin("jvm")
    id("gg.essential.loom")
    id("dev.architectury.architectury-pack200")
}

group = "best.spaghetcodes"
version = "2.0.0" // Le seul endroit où l'écrire : le code et mcmod.info la reprennent d'ici

val minecraftVersion = "1.8.9"
val essential = "gg.essential:essential-1.8.9-forge:4955+g395141645"

loom {
    runConfigs {
        named("client") {
            ideConfigGenerated(true)
        }
    }

    launchConfigs {
        getByName("client") {
            arg("--tweakClass", "gg.essential.loader.stage0.EssentialSetupTweaker")
            arg("--mixin", "mixins.kira.json")
        }
    }

    forge {
        pack200Provider.set(Pack200Adapter())
        mixinConfig("mixins.kira.json")
    }

    mixin {
        defaultRefmapName.set("mixins.kira.refmap.json")
    }
}

repositories {
    mavenCentral()
    maven("https://repo.essential.gg/repository/maven-public")
    maven("https://repo.spongepowered.org/repository/maven-public")
}

val embed: Configuration by configurations.creating
configurations.implementation.get().extendsFrom(embed)

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings("de.oceanlabs.mcp:mcp_stable:22-$minecraftVersion")
    forge("net.minecraftforge:forge:$minecraftVersion-11.15.1.2318-$minecraftVersion")

    // Essential fournit Vigilance et Kotlin au lancement du jeu ; seul son chargeur est dans le .jar
    compileOnly(essential)
    embed("gg.essential:loader-launchwrapper:1.1.3")

    compileOnly("org.spongepowered:mixin:0.8.5-SNAPSHOT")
    annotationProcessor("org.spongepowered:mixin:0.8.5-SNAPSHOT:processor")

    testImplementation(kotlin("test-junit"))
    testImplementation(essential)
}

val generateBuildInfo by tasks.registering {
    val version = project.version.toString()
    val folder = layout.buildDirectory.dir("generated/buildInfo")
    inputs.property("version", version)
    outputs.dir(folder)
    doLast {
        val file = folder.get().file("best/spaghetcodes/kira/BuildInfo.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package best.spaghetcodes.kira

            /** Écrit par Gradle. */
            object BuildInfo {
                const val VERSION = "$version"
            }

            """.trimIndent()
        )
    }
}

kotlin.sourceSets["main"].kotlin.srcDir(generateBuildInfo)

tasks {
    jar {
        from(embed.files.map { zipTree(it) })

        manifest.attributes(
            mapOf(
                "ModSide" to "CLIENT",
                "TweakClass" to "gg.essential.loader.stage0.EssentialSetupTweaker",
                "MixinConfigs" to "mixins.kira.json"
            )
        )
    }

    processResources {
        val values = mapOf("version" to project.version, "mcversion" to minecraftVersion)
        inputs.properties(values)
        filesMatching("mcmod.info") { expand(values) }
    }

    withType<JavaCompile> {
        options.release.set(8)
    }

    test {
        testLogging {
            exceptionFormat = TestExceptionFormat.FULL
            showStandardStreams = true
        }
    }
}
