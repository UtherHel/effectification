import me.modmuss50.mpp.ReleaseType

plugins {
    // This plugin applies the correct loom variant based on the Minecraft version
    id("dev.kikugie.loom-back-compat")
    id("me.modmuss50.mod-publish-plugin")
    alias(ft.plugins.default)
    alias(ft.plugins.fabric)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-fabric"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

loom {
    fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json") // Useful for interface injection

    decompilerOptions.named("vineflower") {
        options.put("mark-corresponding-synthetics", "1") // Adds names to lambdas - useful for mixins
    }

    runConfigs.all {
        preferGradleTask = true
        generateRunConfig = true
        runDirectory = rootProject.file("run") // Shares the run directory between versions
        jvmArguments.add("-Dmixin.debug.export=true") // Exports transformed classes for debugging
    }
}

fletchingTable {
    // Registers classes annotated with `@Mixin` in the mixin config
    mixins.configure(sourceSets.main) {
        mixin("effectification.mixins.json")
    }

    // Adds elements annotated with `@Entrypoint` to fabric.mod.json
    fabric.configure(sourceSets.main) {
    }

    // Converts language files in `assets/*/lang/` to Json
    lang.configure(sourceSets.main) {}
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    // Applies Mojang Mappings on obfuscated versions
    loomx.applyMojangMappings()

    // Use `mod{dependency type}` even on 26.1+ - loom-back-compat converts them
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    // Networking and the data pack reload listener
    modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")

    // Unit tests (src/test): JUnit 5 inside the Fabric loader, so Minecraft classes and the mod's mixins are available
    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("net.fabricmc:fabric-loader-junit:${sc.properties["deps.fabric_loader"]}")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava

    toolchain {
        vendor = JvmVendorSpec.ADOPTIUM
        languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
    }
}

tasks {
    test {
        useJUnitPlatform()
        // the tests write only into JUnit temp dirs; keep the shared run/ directory out of it
        workingDir = layout.buildDirectory.dir("test-run").get().asFile.also { it.mkdirs() }
        testLogging {
            events("failed", "skipped")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    withType<ProcessResources>().configureEach {
        val mixinJava = "JAVA_${requiredJava.majorVersion}"
        filesMatching("*.mixins.json") { expand("java" to mixinJava) }
    }

    processResources {
        fun MutableMap<String, String>.register(key: String, property: String) {
            val value: String = sc.properties[property]
            inputs.property(key, value)
            set(key, value)
        }

        val props = buildMap {
            register("id", "mod.id")
            register("name", "mod.name")
            register("version", "mod.version")
            register("minecraft", "mod.mc_compat")
            register("loader", "mod.loader_compat")
            register("fabric_api", "deps.fabric_api")
            put("java", requiredJava.majorVersion)
        }
        inputs.property("java", requiredJava.majorVersion)

        filesMatching("fabric.mod.json") { expand(props) }

        exclude("META-INF/neoforge.mods.toml", "META-INF/mods.toml", "pack.mcmeta")
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        // loomx.mod(Sources)Jar returns the jar task for the applied loom variant
        from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
        into(rootProject.layout.buildDirectory.file("libs/${sc.properties["mod.version"]}"))
    }
}

publishMods {
    val publishMr: Boolean = sc.properties.getAs("publish.modrinth")
    val publishCf: Boolean = sc.properties.getAs("publish.curseforge")
    val publishRelease: Boolean = sc.properties.getAs("publish.github")
    // Read only when a publish task asks for them, never while configuring other builds
    val modrinthToken = providers.provider { env.fetchOrNull("MODRINTH_TOKEN") }
    val curseforgeToken = providers.provider { env.fetchOrNull("CURSEFORGE_TOKEN") }
    val releaseToken = providers.provider { env.fetchOrNull("GITHUB_TOKEN") }

    dryRun = providers.provider {
        sc.properties.getAs<Boolean>("publish.dry_run")
            || (publishMr && !modrinthToken.isPresent)
            || (publishCf && !curseforgeToken.isPresent)
            || (publishRelease && !releaseToken.isPresent)
    }
    type = ReleaseType.of(sc.properties["publish.status"])
    file = loomx.modJar.flatMap { it.archiveFile }
    additionalFiles.from(loomx.modSourcesJar.flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} Fabric ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("fabric")

    if (publishMr) modrinth {
        projectId = sc.properties["publish.modrinth_id"]
        accessToken = modrinthToken
        // Project page = README.md, written once per publish (by publish.modrinth_description_variant only);
        // the version changelog = CHANGELOG-latest.md, sent with every version
        val descriptionVariant: String = sc.properties["publish.modrinth_description_variant"]
        if (project.name == descriptionVariant) {
            projectDescription = providers.fileContents(rootProject.layout.projectDirectory.file("README.md")).asText
        }
        minecraftVersions.addAll(compatibleVersions)
        requires("fabric-api")
    }

    if (publishCf) curseforge {
        projectId = sc.properties["publish.curseforge_id"]
        accessToken = curseforgeToken
        minecraftVersions.addAll(compatibleVersions)
        client = true
        server = true
        requires("fabric-api")
    }

    if (publishRelease) github {
        accessToken = releaseToken
        parent(rootProject.tasks.named("publishGithub"))
    }
}

// The publish tasks hold the access tokens: keep them out of the configuration cache
tasks.withType<me.modmuss50.mpp.PublishModTask>().configureEach {
    notCompatibleWithConfigurationCache("holds access tokens")
}
