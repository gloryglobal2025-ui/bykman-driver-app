allprojects {
    repositories {
        google()
        mavenCentral()
    }

    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            substitute(module("com.google.android.gms:play-services-maps"))
                .using(
                    module(
                        "com.google.android.libraries.navigation:navigation:7.9.0"
                    )
                )
                .because(
                    "Navigation SDK supplies Maps classes for the app and Flutter Maps plugin"
                )
        }
    }
}

val newBuildDir: Directory =
    rootProject.layout.buildDirectory.dir("../../build").get()

rootProject.layout.buildDirectory.value(newBuildDir)

subprojects {
    val newSubprojectBuildDir: Directory = newBuildDir.dir(project.name)
    project.layout.buildDirectory.value(newSubprojectBuildDir)
}

subprojects {
    project.evaluationDependsOn(":app")
}

subprojects {
    if (name in setOf("flutter_keyboard_visibility", "video_thumbnail")) {
        plugins.withId("com.android.library") {
            extensions.configure<
                com.android.build.api.variant.LibraryAndroidComponentsExtension
            > {
                finalizeDsl { androidDsl ->
                    androidDsl.compileSdk = 36
                }
            }
        }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
