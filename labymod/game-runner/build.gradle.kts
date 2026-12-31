// Minecraft 26.3: the HUD and screens are the Fabric build's own client code (fabric/common/client and the
// plain-Minecraft parts of fabric/v26_3), compiled against LabyMod's 26.3 game classes. Only the Fabric-specific
// glue is replaced by LabyMod code in src/v26_3:
//   NoctenClient (entry point, key mappings)  -> NoctenLaby + NoctenClient key bindings + core listeners
//   HudBridge (Fabric HudElementRegistry)      -> HudBridge + mixins/MixinHud
//   GuiMixin (pause menu -> Nocten rail)       -> mixins/MixinGui (also honours the LabyMod "Enabled" switch)
//   FabricLoader                               -> LabyLoader
//   NoctenScreen (26.3 shim)                   -> synced as NoctenScreenBase, extended by NoctenScreen
//   NoctenInventoryScreen / NoctenCreativeScreen / NoctenDeathScreen (26.3 shims) -> synced as they are (plain Minecraft)
//   Container skins' 26.3 mixins (mixin/Container*Mixin, RecipeBookTintMixin) -> synced as they are (v26_3 mixin/*.java)
// The files are copied into build/ at build time and never forked into src/.
val noctenPackage = "dev.caspel.nocten.labymod.v26_3.client"
val mixinPackage = "dev.caspel.nocten.labymod.v26_3.mixins"
val fabricDir = rootProject.layout.projectDirectory.dir("../fabric")

val syncNoctenClientV26_3 = tasks.register<Sync>("syncNoctenClientV26_3") {
    description = "Syncs the version-independent Fabric client code of Nocten into the 26.3 source set."
    from(fabricDir.dir("common/client/java")) {
        include("dev/caspel/nocten/fabric/*.java", "dev/caspel/nocten/fabric/mixin/*.java")
        exclude("dev/caspel/nocten/fabric/mixin/GuiMixin.java")
    }
    from(fabricDir.dir("v26_3/src/client/java")) {
        include("dev/caspel/nocten/fabric/mixin/*.java")
        // The Nocten inventory's 26.3 screen shims (vanilla InventoryScreen / CreativeModeInventoryScreen subclasses).
        include("dev/caspel/nocten/fabric/NoctenInventoryScreen.java", "dev/caspel/nocten/fabric/NoctenCreativeScreen.java")
        // The Nocten death screen's 26.3 shim (a vanilla DeathScreen subclass).
        include("dev/caspel/nocten/fabric/NoctenDeathScreen.java")
    }
    // Fabric's 26.3 Screen shim becomes the base of LabyMod's NoctenScreen (src/v26_3), which only adds a fix for
    // LabyMod's theme background.
    from(fabricDir.dir("v26_3/src/client/java")) {
        include("dev/caspel/nocten/fabric/NoctenScreen.java")
        rename { "NoctenScreenBase.java" }
        filter { line: String -> line.replace("NoctenScreen", "NoctenScreenBase") }
    }
    includeEmptyDirs = false
    eachFile {
        path = path
            .replace("dev/caspel/nocten/fabric/mixin/", mixinPackage.replace('.', '/') + "/")
            .replace("dev/caspel/nocten/fabric/", noctenPackage.replace('.', '/') + "/")
    }
    filter { line: String ->
        if (line.startsWith("import net.fabricmc.")) ""
        else line
            .replace("dev.caspel.nocten.fabric.mixin", mixinPackage)
            .replace("dev.caspel.nocten.fabric", noctenPackage)
    }
    into(layout.buildDirectory.dir("generated/sources/noctenClient/v26_3"))
}

sourceSets.matching { it.name == "v26_3" }.configureEach {
    java.srcDir(syncNoctenClientV26_3)
}
