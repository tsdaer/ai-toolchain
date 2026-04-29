import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.1.0"
    id("org.jetbrains.intellij.platform") version "2.7.1"
    id("org.jetbrains.changelog") version "2.2.0"
}

val commonmarkVersion = "0.28.0"

val sqliteVersion = "3.53.0.0"
val latexVersion = "1.0.7"

    repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        create("CL", "2025.2.5")
        // Add necessary plugin dependencies for compilation here, example:
        // bundledPlugin("org.intellij.plugins.markdown")
    }
    implementation("org.jetbrains.kotlin:kotlin-stdlib")

    implementation("org.commonmark:commonmark:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-gfm-tables:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-autolink:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-task-list-items:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-image-attributes:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-footnotes:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-gfm-alerts:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-yaml-front-matter:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-heading-anchor:${commonmarkVersion}")
    implementation("org.commonmark:commonmark-ext-ins:${commonmarkVersion}")

    // 使用数据库完成聊天消息的存取
    implementation("org.xerial:sqlite-jdbc:${sqliteVersion}")

    implementation("org.scilab.forge:jlatexmath:${latexVersion}")
}

// Configure IntelliJ Platform Gradle Plugin - read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-extension.html
intellijPlatform {
    pluginConfiguration {
        // Extract the <!-- Plugin description --> section from README.md and provide for the plugin's manifest
        description = providers.fileContents(layout.projectDirectory.file("README.md")).asText.map {
            val start = "<!-- Plugin description -->"
            val end = "<!-- Plugin description end -->"

            with(it.lines()) {
                if (!containsAll(listOf(start, end))) {
                    throw GradleException("Plugin description section not found in README.md:\n$start ... $end")
                }
                subList(indexOf(start) + 1, indexOf(end)).joinToString("\n").let(::markdownToHTML)
            }
        }

        val changelog = project.changelog // local variable for configuration cache compatibility
        // Get the latest available change notes from the changelog file
        changeNotes = version.map { pluginVersion ->
            with(changelog) {
                renderItem(
                    (getOrNull(pluginVersion) ?: getUnreleased())
                        .withHeader(false)
                        .withEmptySections(false),
                    Changelog.OutputType.HTML,
                )
            }
        }
    }
}

// Configure Gradle Changelog Plugin - read more: https://github.com/JetBrains/gradle-changelog-plugin
changelog {
    groups.empty()
    repositoryUrl = providers.gradleProperty("pluginRepositoryUrl")
    versionPrefix = ""
}

tasks {
    publishPlugin {
        dependsOn(patchChangelog)
    }
}
