rootProject.name = "morphe-patches"

pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
        google()
        maven { url = uri("https://jitpack.io") }
    }
}

plugins {
    id("software.morphe.patches") version "2.3.1"
}

settings {
    extensions {
        defaultNamespace = "app.template.extension"
    }
}
