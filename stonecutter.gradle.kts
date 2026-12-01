import me.modmuss50.mpp.ReleaseType

plugins {
    id("net.neoforged.moddev") version "2.0.148" apply false
    id("net.neoforged.moddev.legacyforge") version "2.0.148" apply false
    id("me.modmuss50.mod-publish-plugin") version "2.2.1"
    id("co.uzzu.dotenv.gradle") version "4.0.0"
}

stonecutter active "1.21.1-fabric"

// See https://stonecutter.kikugie.dev/wiki/config/params
stonecutter parameters {
    val (version, loader) = current.project.split('-', limit = 2)

    // Makes version- and loader-specific properties apply from `stonecutter.properties.toml`
    properties {
        tags(version, loader)
    }

    // Adds constants to Stonecutter comments (i.e. for `//? if fabric {...`)
    constants {
        match(loader, "fabric", "neoforge", "forge")
    }

    swaps["mod_version"] = "\"${properties["mod.version"]}\";"
    swaps["minecraft"] = "\"${current.version}\";"

    replacements {
        string(current.parsed >= "1.21.11") {
            replace("ResourceLocation", "Identifier")
        }

        string(current.parsed >= "26.1") {
            replace("classTweaker v2 named", "classTweaker v2 official")
        }
    }
}

val publishRelease: Boolean = sc.properties.getAs("publish.github")

// README.md reaches the Modrinth page from one version only (build.*.gradle.kts): it has to be a real version
val descriptionVariant: String = sc.properties["publish.modrinth_description_variant"]
if (sc.properties.getAs<Boolean>("publish.modrinth") && subprojects.none { it.name == descriptionVariant }) {
    throw GradleException("publish.modrinth_description_variant = \"$descriptionVariant\" is not one of the versions")
}

publishMods {
    // Read only when a publish task asks for it, never while configuring other builds
    val releaseToken = providers.provider { env.fetchOrNull("GITHUB_TOKEN") }
    dryRun = providers.provider {
        sc.properties.getAs<Boolean>("publish.dry_run") || (publishRelease && !releaseToken.isPresent)
    }

    type = ReleaseType.of(sc.properties["publish.status"])
    version = sc.properties["mod.version"]
    displayName = "${sc.properties["mod.name"]} ${sc.properties["mod.version"]}"
    changelog = providers.fileContents(layout.projectDirectory.file("CHANGELOG-latest.md")).asText

    // The release itself; the jars are attached by publishGithub of every version (parent(...) in build.*.gradle.kts)
    if (publishRelease) github {
        accessToken = releaseToken
        repository = "UtherHel/effectification"
        commitish = "main"
        tagName = "v${sc.properties["mod.version"]}"
        allowEmptyFiles = true
    }
}

// The publish tasks hold the access tokens: keep them out of the configuration cache
tasks.withType<me.modmuss50.mpp.PublishModTask>().configureEach {
    notCompatibleWithConfigurationCache("holds access tokens")
}

// allowEmptyFiles is only there for the parent release: refuse to create it when no version attaches its jars
if (publishRelease) tasks.named("publishGithub") {
    val graph = gradle.taskGraph
    doFirst {
        if (graph.allTasks.none { it.name == "publishGithub" && it.path != ":publishGithub" }) {
            throw GradleException("publishGithub of the root project would create a release with no files; run publishMods or the versions' publishGithub")
        }
    }
}

stonecutter tasks {
    order("publishModrinth")
    order("publishCurseforge")
}
