import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.file.RelativePath
import org.gradle.api.tasks.Sync
import java.io.File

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

fun latestNativeArtifacts(root: File, libraryName: String): List<File> =
    root
        .walkTopDown()
        .filter { it.isFile && it.name == libraryName }
        .groupBy { it.parentFile.name }
        .mapNotNull { (_, files) -> files.maxByOrNull(File::lastModified) }
        .sortedBy { it.parentFile.name }

tasks.register<Sync>("stageNativeArtifacts") {
    group = "build"
    description = "Stages debug and release libaudiodsp.so artifacts with stable paths."
    dependsOn("assembleDebug", ":app:assembleRelease")
    duplicatesStrategy = DuplicatesStrategy.FAIL
    into(layout.buildDirectory.dir("outputs/native-artifacts"))

    from(
        providers.provider {
            latestNativeArtifacts(
                layout.buildDirectory.dir("intermediates/cxx/Debug").get().asFile,
                "libaudiodsp.so",
            )
        }
    ) {
        eachFile {
            val abi = file.parentFile.name
            relativePath = RelativePath(true, "debug", "unstripped", abi, name)
        }
    }

    from(
        providers.provider {
            latestNativeArtifacts(
                layout.buildDirectory.dir("intermediates/cxx/RelWithDebInfo").get().asFile,
                "libaudiodsp.so",
            )
        }
    ) {
        eachFile {
            val abi = file.parentFile.name
            relativePath = RelativePath(true, "release", "unstripped", abi, name)
        }
    }

    from(
        providers.provider {
            latestNativeArtifacts(
                project(":app").layout.buildDirectory.dir(
                    "intermediates/stripped_native_libs/release/stripReleaseDebugSymbols/out/lib"
                ).get().asFile,
                "libaudiodsp.so",
            )
        }
    ) {
        eachFile {
            val abi = file.parentFile.name
            relativePath = RelativePath(true, "release", "stripped", abi, name)
        }
    }
}
