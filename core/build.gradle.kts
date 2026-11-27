// Pure Kotlin logic with no Android dependencies: book data rules, pacing, progression.
plugins {
  alias(libs.plugins.kotlin.jvm)
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  testImplementation(libs.junit)
  testImplementation(libs.kotlin.test.junit)
}
