buildscript {
    dependencies {
        // AGP bundles its own Kotlin compiler. LiteRT-LM is built with Kotlin 2.4, so use a matching one.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
