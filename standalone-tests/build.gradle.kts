plugins {
    kotlin("jvm") version "2.1.20"
}

repositories {
    mavenCentral()
}

sourceSets {
    main {
        kotlin.srcDir("../overlay/mobile/android/fenix/app/src/main/java")
        kotlin.include("org/mozilla/fenix/freenet/FreenetUrlResolver.kt")
    }
    test {
        kotlin.srcDir("../overlay/mobile/android/fenix/app/src/test/java")
        kotlin.include("org/mozilla/fenix/freenet/FreenetUrlResolverTest.kt")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

tasks.test {
    testLogging {
        events("passed", "skipped", "failed")
    }
}
