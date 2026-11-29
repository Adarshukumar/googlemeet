// Meet Agent — Android settings
// Single-module app for v0.01. See /google-meet-ai-agent-blueprint for the full plan.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "MeetAgent"
include(":app")
