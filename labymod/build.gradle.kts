plugins {
    id("net.labymod.labygradle")
    id("net.labymod.labygradle.addon")
}

val versions = providers.gradleProperty("net.labymod.minecraft-versions").get().split(";")

group = "dev.caspel.nocten"
version = providers.environmentVariable("VERSION").getOrElse("0.1.0-dev")

labyMod {
    defaultPackageName = "dev.caspel.nocten.labymod"

    minecraft {
        registerVersion(versions.toTypedArray()) {
            runs {
                getByName("client") {
                    // When the property is set to true, you can log in with a Minecraft account
                    // devLogin = true

                    // Dev only: -Pnocten.quickPlay="World" opens that singleplayer world from run/client/saves.
                    providers.gradleProperty("nocten.quickPlay").orNull?.let { args("--quickPlaySingleplayer", it) }
                }
            }
        }
    }

    addonInfo {
        namespace = "nocten"
        displayName = "Nocten"
        author = "Caspel"
        description = "Curved hotbar thread, spring selection diamond, and item-lore HUD widgets for LabyMod 4."
        minecraftVersion = "*"
        version = rootProject.version.toString()
    }
}

subprojects {
    plugins.apply("net.labymod.labygradle")
    plugins.apply("net.labymod.labygradle.addon")

    group = rootProject.group
    version = rootProject.version

    extensions.findByType(JavaPluginExtension::class.java)?.apply {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
