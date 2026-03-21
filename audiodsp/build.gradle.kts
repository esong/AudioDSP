import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.bundling.Zip
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.yksong.audiodsp"
    ndkVersion = "28.1.13356709"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk = 27
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=none"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "release-rules.pro"
            )
            consumerProguardFiles("consumer-rules.pro")
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        buildConfig = false
    }
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
}

fun Project.aarOutput(buildType: String) =
    layout.buildDirectory.file("outputs/aar/${project.name}-$buildType.aar")

fun formatDeliverySizeReport(debugAar: File, releaseAar: File): String {
    val debugSize = debugAar.length()
    val releaseSize = releaseAar.length()
    val deltaBytes = debugSize - releaseSize
    val deltaPercent =
        if (debugSize == 0L) {
            0.0
        } else {
            (deltaBytes.toDouble() / debugSize.toDouble()) * 100.0
        }
    val roundedDeltaPercent =
        BigDecimal.valueOf(deltaPercent).setScale(2, RoundingMode.HALF_UP).toPlainString()

    return buildString {
        appendLine("debug-unstripped AAR size (bytes): $debugSize")
        appendLine("release-stripped AAR size (bytes): $releaseSize")
        appendLine("absolute byte delta: $deltaBytes")
        appendLine("percentage delta (vs debug-unstripped): $roundedDeltaPercent%")
    }
}

val deliveryOutputDirectory = layout.buildDirectory.dir("outputs/aar-comparison")
val deliveryReportFile = layout.buildDirectory.file("outputs/aar-comparison/size-report.txt")
val debugUnstrippedJniDirectory =
    layout.buildDirectory.dir("intermediates/merged_native_libs/debug/mergeDebugNativeLibs/out/lib")

val exportDebugUnstrippedAar =
    tasks.register<Zip>("exportDebugUnstrippedAar") {
        group = "build"
        description = "Exports a debug AAR with unstripped JNI libraries."
        dependsOn("assembleDebug")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        archiveFileName.set("${project.name}-debug-unstripped.aar")
        destinationDirectory.set(deliveryOutputDirectory)

        from({ zipTree(aarOutput("debug").get().asFile) }) {
            exclude("jni/**/libaudiodsp.so")
        }

        from(debugUnstrippedJniDirectory) {
            include("**/libaudiodsp.so")
            into("jni")
        }
    }

val exportReleaseStrippedAar =
    tasks.register<Copy>("exportReleaseStrippedAar") {
        group = "build"
        description = "Exports the stripped release AAR with a stable delivery name."
        dependsOn("assembleRelease")
        into(deliveryOutputDirectory)
        from(aarOutput("release"))
        rename { "${project.name}-release-stripped.aar" }
    }

tasks.register("exportDeliveryAars") {
    group = "build"
    description = "Exports debug-unstripped and release-stripped AAR deliverables."
    dependsOn(exportDebugUnstrippedAar, exportReleaseStrippedAar)
    outputs.file(deliveryReportFile)

    doLast {
        val debugAar = deliveryOutputDirectory.get().file("${project.name}-debug-unstripped.aar").asFile
        val releaseAar = deliveryOutputDirectory.get().file("${project.name}-release-stripped.aar").asFile
        val reportFile = deliveryReportFile.get().asFile

        reportFile.parentFile.mkdirs()
        reportFile.writeText(formatDeliverySizeReport(debugAar, releaseAar))
    }
}
