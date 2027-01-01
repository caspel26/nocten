import net.labymod.labygradle.common.extension.LabyModAnnotationProcessorExtension.ReferenceType

// Shared, pure-Java Nocten core (../core). Copied into build/ at build time, never forked into src/.
val syncNoctenCore = tasks.register<Sync>("syncNoctenCore") {
    description = "Syncs dev.caspel.nocten.core from ../../core into build/generated without forking."
    from(rootProject.layout.projectDirectory.dir("../core/src/main/java")) {
        include("dev/caspel/nocten/core/**/*.java")
    }
    into(layout.buildDirectory.dir("generated/sources/noctenCore/java"))
}

// Brand assets of the Fabric build (fonts, GUI sprites). Shared so both builds look identical.
val syncNoctenAssets = tasks.register<Sync>("syncNoctenAssets") {
    description = "Syncs the Nocten brand assets (fonts, sprites, lang) from ../../fabric/common/resources."
    from(rootProject.layout.projectDirectory.dir("../fabric/common/resources")) {
        include("assets/nocten/font/**", "assets/nocten/textures/gui/**", "assets/nocten/lang/**", "assets/nocten/pulse/**", "licenses/**")
    }
    into(layout.buildDirectory.dir("generated/resources/noctenAssets"))
}

sourceSets {
    named("main") {
        java.srcDir(syncNoctenCore)
        resources.srcDir(syncNoctenAssets)
    }
}

dependencies {
    labyProcessor()
    api(project(":api"))
}

labyModAnnotationProcessor {
    referenceType = ReferenceType.DEFAULT
}

// LabyGradle drops an .assetsroot marker and a resources_index.json into every resource directory, the generated
// one included. LabyMod only exposes indexed files to Minecraft's resource manager (fonts, GUI sprite atlas), so
// the index is rewritten here over everything that ends up in assets/nocten.
tasks.named<ProcessResources>("processResources") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    val assets = destinationDir.resolve("assets/nocten")
    doLast {
        val entries = assets.walkTopDown()
            .filter { it.isFile && !it.name.startsWith(".") }
            .map { "nocten:" + it.relativeTo(assets).invariantSeparatorsPath }
            .toMutableSet()
        entries.add("nocten:resources_index.json")
        val json = entries.sorted().joinToString(",", "{\"resources\":{\"shared\":[", "]}}") { "\"" + it + "\"" }
        assets.resolve("resources_index.json").writeText(json)
    }
}
