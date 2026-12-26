import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import dev.architectury.pack200.java.Pack200Adapter
import net.fabricmc.loom.task.RemapJarTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    kotlin("jvm")
    id("gg.essential.loom")
    id("dev.architectury.architectury-pack200")
    id("com.github.johnrengelman.shadow")
}

group = "best.spaghetcodes"
version = "2.0.0" // Le seul endroit où l'écrire : le code et mcmod.info la reprennent d'ici

val minecraftVersion = "1.8.9"
val mixinTweaker = "org.spongepowered.asm.launch.MixinTweaker"

loom {
    runConfigs {
        named("client") {
            ideConfigGenerated(true)
        }
    }

    launchConfigs {
        getByName("client") {
            arg("--tweakClass", mixinTweaker)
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
    maven("https://repo.spongepowered.org/repository/maven-public")
}

/** Ce que le .jar emporte avec lui : aucun autre mod n'est nécessaire, et rien n'est téléchargé au lancement. */
val bundled: Configuration by configurations.creating
configurations.implementation.get().extendsFrom(bundled)

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings("de.oceanlabs.mcp:mcp_stable:22-$minecraftVersion")
    forge("net.minecraftforge:forge:$minecraftVersion-11.15.1.2318-$minecraftVersion")

    bundled(kotlin("stdlib-jdk8"))
    // 0.7.11 est la version prévue pour Minecraft 1.8.9. Le générateur, lui, ne sert qu'à compiler
    bundled("org.spongepowered:mixin:0.7.11-SNAPSHOT") { isTransitive = false }
    annotationProcessor("org.spongepowered:mixin:0.8.5-SNAPSHOT:processor")

    testImplementation(kotlin("test-junit"))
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

/** Un second mod, jamais livré : il essaie Kira dans un vrai Minecraft (.github/scripts/essai-en-jeu.sh). */
val gameTest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().run { output + compileClasspath }
}

kotlin {
    // La version de Java du jeu. Avec une plus récente, le code pourrait appeler des fonctions qui n'y existent pas
    jvmToolchain { (this as JavaToolchainSpec).languageVersion.set(JavaLanguageVersion.of(8)) }

    sourceSets["main"].kotlin.srcDir(generateBuildInfo)
    for (name in listOf("test", "gameTest")) sourceSets[name].kotlin.srcDir("src/testShared/kotlin")
    target.compilations["gameTest"].associateWith(target.compilations["main"])
}

tasks {
    val unfinishedJars = layout.buildDirectory.dir("devlibs")

    // D'autres mods emportent aussi Kotlin, dans d'autres versions : le nôtre change de nom
    fun ShadowJar.renameKotlin() = relocate("kotlin.", "best.spaghetcodes.kira.shaded.kotlin.")

    jar {
        destinationDirectory.set(unfinishedJars)
        manifest.attributes(
            "ModSide" to "CLIENT",
            "TweakClass" to mixinTweaker,
            "MixinConfigs" to "mixins.kira.json",
            // Sans ces deux lignes, Forge ne verrait dans le .jar que le chargeur de mixins, pas le mod
            "FMLCorePluginContainsFMLMod" to true,
            "ForceLoadAsMod" to true
        )
    }

    shadowJar {
        destinationDirectory.set(unfinishedJars)
        archiveClassifier.set("all-dev")
        configurations = listOf(bundled)
        dependencies { exclude(dependency("org.jetbrains:annotations")) }
        renameKotlin()
        exclude(
            "META-INF/maven/**", "META-INF/versions/**", "META-INF/*.kotlin_module", "**/*.kotlin_builtins",
            "META-INF/services/javax.annotation.processing.Processor", "org/spongepowered/tools/**"
        )
    }

    named<RemapJarTask>("remapJar") {
        input.set(shadowJar.flatMap { it.archiveFile })
        archiveClassifier.set("")
    }

    val gameTestJar by registering(ShadowJar::class) {
        from(gameTest.output)
        archiveBaseName.set("kira-essai")
        archiveClassifier.set("dev")
        destinationDirectory.set(unfinishedJars)
        renameKotlin()
    }

    val remapGameTestJar by registering(RemapJarTask::class) {
        input.set(gameTestJar.flatMap { it.archiveFile })
        archiveBaseName.set("kira-essai")
        destinationDirectory.set(layout.buildDirectory.dir("gameTest"))
    }

    build { dependsOn(remapGameTestJar) }

    processResources {
        val values = mapOf("version" to project.version, "mcversion" to minecraftVersion)
        inputs.properties(values)
        filesMatching("mcmod.info") { expand(values) }
    }

    test {
        testLogging.exceptionFormat = TestExceptionFormat.FULL
    }
}
