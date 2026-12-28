import net.labymod.labygradle.common.extension.LabyModAnnotationProcessorExtension.ReferenceType

val syncNoctenCore = tasks.register<Sync>("syncNoctenCore") {
    description = "Syncs the pure-Java dev.caspel.nocten.core classes used by LabyMod from ../../core into build/generated without forking."
    from(rootProject.layout.projectDirectory.dir("../core/src/main/java")) {
        include(
            "dev/caspel/nocten/core/HotbarLayout.java",
            "dev/caspel/nocten/core/LoreModel.java",
            "dev/caspel/nocten/core/SeenItems.java",
            "dev/caspel/nocten/core/SlotSwitchController.java",
            "dev/caspel/nocten/core/Spring.java",
            "dev/caspel/nocten/core/Themes.java"
        )
    }
    into(layout.buildDirectory.dir("generated/sources/noctenCore/java"))
}

sourceSets {
    named("main") {
        java.srcDir(syncNoctenCore)
    }
}

dependencies {
    labyProcessor()
    api(project(":api"))
}

labyModAnnotationProcessor {
    referenceType = ReferenceType.DEFAULT
}
